/*
 * Copyright (c) 2023 Lunabee Studio
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Created by Lunabee Studio / Date - 4/7/2023 - for the oneSafe6 SDK.
 * Last modified 4/7/23, 12:24 AM
 */

import org.gradle.kotlin.dsl.support.uppercaseFirstChar

plugins {
    alias(libs.plugins.lbDetekt)
}

lbDetekt {
    config.setFrom(files(lunabeeConfig, "$projectDir/onesafe-detekt-config.yml"))
}

setupTestTask()

// Dagger/Hilt's aggregating javac task (`hiltJavaCompile*`) bundles kotlin-metadata-jvm 2.2.20, which only
// reads Kotlin metadata up to version 2.3.0. Our sources are compiled with Kotlin 2.3.21, emitting metadata
// 2.4.0, so the Hilt annotation processor fails with "Provided Metadata instance has version 2.4.0, while
// maximum supported version is 2.3.0". Force kotlin-metadata-jvm to match the Kotlin version on the Hilt
// annotation-processor classpath of every module. (The KSP path is unaffected — it uses the Kotlin compiler.)
subprojects {
    configurations.matching { it.name.startsWith("hiltAnnotationProcessor") }.configureEach {
        resolutionStrategy.force(libs.kotlin.metadata.jvm.get())
    }

    // Robolectric 4.17 boots the SDK 36 application environment through `ApplicationSharedMemory`, whose shadow
    // reaches `jdk.internal.access.SharedSecrets` by reflection. The JDK 21 module system denies that access to the
    // unnamed module, so every Robolectric test fails with "Failed to interact with raw FileDescriptor internals".
    // https://github.com/robolectric/robolectric/issues/11434
    tasks.withType<Test>().configureEach {
        jvmArgs("--add-exports=java.base/jdk.internal.access=ALL-UNNAMED")
    }
}

fun Project.setupTestTask() {
    // TODO to improve if possible
    //  Ideally, everything should be handle with external scripts on CI side
    tasks.register("allTests") {
        group = "verification"
        description = "Run all gradle unit tests of application and every modules"
    }

    tasks.register("allConnectedTests") {
        group = "verification"
        description = "Run all Android connected test of application and every modules"
    }

    tasks.register("allManagedDeviceTests") {
        group = "verification"
        description = "Run all Android instrumented tests of application and every modules on the Gradle Managed Device " +
            ManagedDevices.Pixel6Api36
    }

    val allTestsTask: Task? = tasks.findByName("allTests")
    val allConnectedTestsTask: Task? = tasks.findByName("allConnectedTests")
    val allManagedDeviceTestsTask: Task? = tasks.findByName("allManagedDeviceTests")
    val excludedTestProjects: List<String> = listOf(
        "Commons_OS6",
        "common-test-android",
        "benchmark-android",
        "macrobenchmark-android",
        "dependency-injection",
        "test-component",
        "mockos5",
        "core-ui:checks",
        "crashlytics-dummy",
        "oneSafe6_KMP:common",
    )

    subprojects {
        afterEvaluate {
            var ancestor = parent
            var qualifiedName = name
            while (ancestor != rootProject && ancestor != null) {
                qualifiedName = "${ancestor.name}:$qualifiedName"
                ancestor = ancestor.parent
            }
            if (excludedTestProjects.any { qualifiedName.contains(it) } || !project.buildFile.exists()) {
                return@afterEvaluate
            }

            val isAndroidLibrary = project.plugins.hasPlugin("android-library")
            val isApp = project.plugins.hasPlugin("com.android.application")
            val isKmp = project.plugins.hasPlugin("org.jetbrains.kotlin.multiplatform")
            val hasEnvironmentFlavor = project.name == "import-export-android" ||
                project.name == "ime-android" ||
                project.name == "migration" ||
                project.name == "login" ||
                project.name == "help"
            val isCryptoModule = project.name == "crypto-android"

            val envFlavor = OSDimensions.Environment.Store.uppercaseFirstChar()
            val appVariant = "$envFlavor${OSDimensions.StoreChannel.Prod.uppercaseFirstChar()}"
            fun resolveTaskPaths(preferredTaskNames: List<String>, fallbackPrefix: String, fallbackSuffix: String): List<String> {
                val existingTaskNames = tasks.names
                val preferredTasks = preferredTaskNames.filter(existingTaskNames::contains)
                if (preferredTasks.isNotEmpty()) {
                    return preferredTasks.map { taskName -> "$path:$taskName" }
                }
                return existingTaskNames
                    .asSequence()
                    .filter { taskName -> taskName.startsWith(fallbackPrefix) && taskName.endsWith(fallbackSuffix) }
                    .sorted()
                    .map { taskName -> "$path:$taskName" }
                    .toList()
            }

            val testTaskPaths = provider {
                when {
                    isApp -> resolveTaskPaths(
                        preferredTaskNames = listOf("test${appVariant}ReleaseUnitTest"),
                        fallbackPrefix = "test",
                        fallbackSuffix = "UnitTest",
                    )

                    isKmp -> resolveTaskPaths(
                        preferredTaskNames = listOf("allTests"),
                        fallbackPrefix = "all",
                        fallbackSuffix = "Tests",
                    )

                    hasEnvironmentFlavor -> resolveTaskPaths(
                        preferredTaskNames = listOf("test${envFlavor}ReleaseUnitTest"),
                        fallbackPrefix = "test",
                        fallbackSuffix = "UnitTest",
                    )

                    isCryptoModule -> resolveTaskPaths(
                        preferredTaskNames = listOf(
                            "testJceReleaseUnitTest",
                            "testTinkReleaseUnitTest",
                        ),
                        fallbackPrefix = "test",
                        fallbackSuffix = "UnitTest",
                    )

                    isAndroidLibrary -> resolveTaskPaths(
                        preferredTaskNames = listOf("testReleaseUnitTest"),
                        fallbackPrefix = "test",
                        fallbackSuffix = "UnitTest",
                    )

                    else -> resolveTaskPaths(
                        preferredTaskNames = listOf("test"),
                        fallbackPrefix = "test",
                        fallbackSuffix = "",
                    )
                }
            }

            // Any androidTest* source set (crypto-android has androidTestJce / androidTestTink): modules without one build no test APK.
            val hasAndroidTestSources = project.file("src").listFiles().orEmpty().any { sourceSet ->
                sourceSet.name.startsWith("androidTest") && sourceSet.walk().any(File::isFile)
            }

            fun androidTestTaskPaths(prefix: String): Provider<List<String>> = provider {
                when {
                    !hasAndroidTestSources -> emptyList()

                    isApp -> resolveTaskPaths(
                        preferredTaskNames = listOf("$prefix${appVariant}DebugAndroidTest"),
                        fallbackPrefix = prefix,
                        fallbackSuffix = "AndroidTest",
                    )

                    hasEnvironmentFlavor -> resolveTaskPaths(
                        preferredTaskNames = listOf("$prefix${envFlavor}DebugAndroidTest"),
                        fallbackPrefix = prefix,
                        fallbackSuffix = "AndroidTest",
                    )

                    isCryptoModule -> resolveTaskPaths(
                        preferredTaskNames = listOf(
                            "${prefix}JceDebugAndroidTest",
                            "${prefix}TinkDebugAndroidTest",
                        ),
                        fallbackPrefix = prefix,
                        fallbackSuffix = "AndroidTest",
                    )

                    isAndroidLibrary -> resolveTaskPaths(
                        preferredTaskNames = listOf("${prefix}DebugAndroidTest"),
                        fallbackPrefix = prefix,
                        fallbackSuffix = "AndroidTest",
                    )

                    else -> emptyList()
                }
            }

            allTestsTask?.dependsOn(testTaskPaths)
            allConnectedTestsTask?.dependsOn(androidTestTaskPaths("connected"))
            allManagedDeviceTestsTask?.dependsOn(androidTestTaskPaths(ManagedDevices.Pixel6Api36))
        }
    }
}

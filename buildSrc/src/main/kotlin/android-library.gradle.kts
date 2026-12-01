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

import org.gradle.accessors.dm.LibrariesForLibs

plugins {
    id("com.android.library")
}

apply(plugin = "compose-unit-test-opt-in")

version = AndroidConfig.OnesafeSdkVersion
group = ProjectConfig.GroupId

android {
    compileSdk { oneSafeVersion() }

    testBuildType = properties["studio.lunabee.testBuildType"] as String

    defaultConfig {
        minSdk = AndroidConfig.MinLibSdk
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    testOptions.targetSdk = AndroidConfig.TargetSdk
    testOptions.setupManagedDevices()

    compileOptions {
        sourceCompatibility = ProjectConfig.JdkVersion
        targetCompatibility = ProjectConfig.JdkVersion
    }

    publishing {
        singleVariant("release") {
            withSourcesJar()
        }
    }
}

kotlin {
    compilerOptions.freeCompilerArgs.add("-Xcontext-parameters")
    compilerOptions.freeCompilerArgs.add("-opt-in=kotlin.uuid.ExperimentalUuidApi")
}

// FIXME workaround https://github.com/gradle/gradle/issues/15383#issuecomment-779893192
val libs: LibrariesForLibs = the<LibrariesForLibs>()

dependencies {
    implementation(libs.javax.inject)

    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.logback.classic)
    testImplementation(project(":common-test"))

    androidTestImplementation(libs.kotlin.test.junit)
    androidTestImplementation(libs.junit4)
    androidTestImplementation(libs.androidx.test.core.ktx)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.hilt.android.testing)
}

kotlin {
    compilerOptions {
        jvmTarget.set(ProjectConfig.JvmTarget)
        freeCompilerArgs.add("-opt-in=kotlin.time.ExperimentalTime")
    }
}

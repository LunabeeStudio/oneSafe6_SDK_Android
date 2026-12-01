/*
 * Copyright (c) 2023-2023 Lunabee Studio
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
 * Last modified 4/7/23, 12:45 AM
 */

plugins {
    id("com.android.library")
}

android {
    namespace = "studio.lunabee.onesafe.test.robolectric"

    compileSdk { oneSafeVersion() }

    defaultConfig {
        minSdk = AndroidConfig.MinLibSdk
        missingDimensionStrategy("crypto", AndroidConfig.CryptoBackendFlavorDefault)
    }

    packaging {
        resources {
            pickFirsts += "META-INF/LICENSE.md"
            pickFirsts += "META-INF/LICENSE-notice.md"
            pickFirsts += "META-INF/DEPENDENCIES"
            pickFirsts += "org/conscrypt/conscrypt.properties"
            pickFirsts += "META-INF/INDEX.LIST"
            pickFirsts += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
    }
}

kotlin {
    compilerOptions.freeCompilerArgs.add("-Xcontext-parameters")
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    api(platform(libs.compose.bom))

    api(libs.compose.ui.test)
    implementation(libs.conscrypt.openjdk.uber)
    implementation(libs.emoji2.bundled)
    implementation(libs.espresso.core)
    implementation(libs.hilt.android.testing)
    api(libs.robolectric)

    // https://github.com/google/conscrypt/issues/649
    api(projects.commonTestAndroid) { exclude(group = "org.conscrypt", module = "conscrypt-android") }
}

kotlin {
    compilerOptions {
        jvmTarget.set(ProjectConfig.JvmTarget)
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(ProjectConfig.JdkVersion.toString()))
    }
}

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
 */

plugins {
    `kmp-library-jvm-convention`
}

group = "studio.lunabee.onesafe"
description = "Crashlytics for iOS Dev and Plus"

kotlin {
    jvm()
    iosSimulatorArm64()
    iosArm64()
    // Opt out of macosArm64: iosMain uses co.touchlab:crashkios (iOS-only) + studio.lunabee.logger:logger-kermit-crashlytics
    // (no macosArm64 variant). No macOS Crashlytics target exists.
    targets.removeAll { it.name == "macosArm64" }

    sourceSets {

        commonMain.dependencies {
            implementation(project.dependencies.platform(libs.lunabee.bom))

            implementation(libs.lblogger)
        }

        iosMain.dependencies {
            implementation(libs.crashkios)
            implementation(libs.lblogger.crashlytics)
        }
    }
}

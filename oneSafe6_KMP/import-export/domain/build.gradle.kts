/*
 * Copyright (c) 2026 Lunabee Studio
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
    alias(libs.plugins.lbDokka)
}

group = "studio.lunabee.onesafe"
description = "oneSafe6 KMP import-export domain layer"

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project.dependencies.platform(libs.lunabee.bom))

            implementation(libs.kotlinx.datetime)
            api(libs.kotlinx.io.core)
            implementation(libs.lbcore)
            implementation(libs.lblogger)

            implementation(projects.oneSafe6KMP.bubblesDomain)
            implementation(projects.oneSafe6KMP.bubblesRepository)
            implementation(projects.oneSafe6KMP.common)
            api(projects.oneSafe6KMP.domain)
            implementation(projects.oneSafe6KMP.error)
            implementation(projects.oneSafe6KMP.messagingDomain)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jvmTest.dependencies {
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.mockk)

            implementation(project(":common-test"))
        }
    }
}

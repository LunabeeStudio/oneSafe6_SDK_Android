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
    `kmp-library-android-convention`
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

group = "studio.lunabee.onesafe"
description = "oneSafe6 KMP local room"

kotlin {
    android {
        namespace = "studio.lunabee.onesafe.storage"
        androidResources.enable = false
    }

    applyDefaultHierarchyTemplate()

    sourceSets {
        commonMain.dependencies {
            implementation(project.dependencies.platform(libs.lunabee.bom))

            api(libs.datastore.core)
            api(libs.datastore.core.okio)
            api(libs.kotlinx.io.core)
            implementation(libs.kotlinx.serialization.protobuf)
            implementation(libs.lbextensions)
            api(libs.room.paging)
            api(libs.room.runtime)
            api(libs.sqlite.bundled)

            api(projects.oneSafe6KMP.bubblesDomain)
            api(projects.oneSafe6KMP.bubblesRepository)
            api(projects.oneSafe6KMP.common)
            api(projects.oneSafe6KMP.domain)
            api(projects.oneSafe6KMP.error)
            api(projects.oneSafe6KMP.importExportDomain)
            api(projects.oneSafe6KMP.importExportRepository)
            api(projects.oneSafe6KMP.localProto)
            api(projects.oneSafe6KMP.messagingDomain)
            api(projects.oneSafe6KMP.messagingRepository)
            api(projects.oneSafe6KMP.repository)
        }

        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }

        androidMain.dependencies {
            implementation(project.dependencies.platform(libs.lunabee.bom))

            implementation(libs.androidx.core.ktx)
            implementation(libs.doubleratchet)
            implementation(libs.hilt.android)
            implementation(libs.javax.inject)
            implementation(libs.kotlin.stdlib)
            implementation(libs.lbcore)
            implementation(libs.lblogger)
            implementation(libs.paging.runtime)
            implementation(libs.room.ktx)
            implementation(libs.sqlcipher.android)

            implementation(projects.importExportDrive)
        }
    }
}

dependencies {
    add("kspAndroid", libs.room.compiler)
    add("kspIosArm64", libs.room.compiler)
    add("kspIosSimulatorArm64", libs.room.compiler)
    add("kspMacosArm64", libs.room.compiler)
}

room {
    schemaDirectory("$projectDir/schemas")
}

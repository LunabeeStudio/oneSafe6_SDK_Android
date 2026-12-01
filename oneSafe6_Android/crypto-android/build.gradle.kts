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
    `android-library`
    `onesafe-publish`
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

description = "Android implementation of oneSafe cryptography"

android {
    publishing {
        singleVariant("jceRelease") {
            withSourcesJar()
        }
    }

    namespace = "studio.lunabee.onesafe.cryptography.android"

    defaultConfig {
        testInstrumentationRunner = "studio.lunabee.onesafe.test.HiltTestRunner"
        missingDimensionStrategy(OSDimensions.Environment.value, OSDimensions.Environment.Store)
    }

    buildTypes {
        release {
            consumerProguardFile("consumer-rules.pro")
        }
    }

    packaging {
        resources.pickFirsts += "META-INF/LICENSE.md"
        resources.pickFirsts += "META-INF/LICENSE-notice.md"
        resources.pickFirsts += "META-INF/DEPENDENCIES"
        resources.pickFirsts += "META-INF/INDEX.LIST"
        resources.pickFirsts += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
    }

    flavorDimensions += AndroidConfig.CryptoBackendFlavorDimension
    productFlavors {
        create(AndroidConfig.CryptoBackendFlavorJce) {
            dimension = AndroidConfig.CryptoBackendFlavorDimension
        }

        create(AndroidConfig.CryptoBackendFlavorTink) {
            dimension = AndroidConfig.CryptoBackendFlavorDimension
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxParallelForks = 10
            }
        }
    }
}

dokka {
    dokkaSourceSets.configureEach {
        if (name != "jceRelease") { // fix multi soruce root issue https://github.com/Kotlin/dokka/issues/3701
            suppress.set(true)
        }
    }
}

val tinkImplementation: Configuration by configurations
val jceImplementation: Configuration by configurations

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    testImplementation(platform(libs.compose.bom))
    implementation(platform(libs.lunabee.bom))

    implementation(libs.preference.ktx) { exclude("androidx.lifecycle", "lifecycle-viewmodel-ktx") }
    implementation(libs.bouncycastle)
    implementation(libs.conscrypt.android) // Used for chachapoly in Jce flavor & as fallback for Rsa
    implementation(libs.datastore)
    implementation(libs.doubleratchet)
    implementation(libs.hilt.android)
    implementation(libs.kotlin.reflect)
    implementation(libs.kotlin.stdlib)
    implementation(libs.kotlinx.datetime)
    implementation(libs.lbextensions.android)
    implementation(libs.lblogger)
    implementation(libs.tink.android) // Used for HKDF
    tinkImplementation(libs.tink.android)

    lintChecks(project(":crypto-android:checks"))
    implementation(projects.oneSafe6KMP.bubblesDomain)
    implementation(projects.oneSafe6KMP.bubblesRepository)
    implementation(projects.oneSafe6KMP.common)
    implementation(projects.oneSafe6KMP.crypto)
    implementation(projects.oneSafe6KMP.cryptoProto)
    implementation(projects.oneSafe6KMP.domain)
    implementation(projects.oneSafe6KMP.error)
    implementation(projects.oneSafe6KMP.importExportDomain)
    implementation(projects.oneSafe6KMP.messagingDomain)

    androidTestImplementation(libs.biometric) // used to check if device has biometric
    kspAndroidTest(libs.dagger.hilt.compiler)
    androidTestImplementation(projects.commonTestAndroid)
    androidTestImplementation(projects.dependencyInjection.testComponent)
    androidTestImplementation(projects.oneSafe6KMP.bubblesDomain)

    testImplementation(libs.biometric) // used to check if device has biometric
    testImplementation(project(":common-test-robolectric"))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.conscrypt.openjdk.uber)
    kspTest(libs.dagger.hilt.compiler)
    testImplementation(libs.hilt.android.testing)
    testImplementation(projects.dependencyInjection.testComponent)
}

plugins {
    `android-library`
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "studio.lunabee.onesafe.help"

    buildFeatures {
        compose = true
    }
    defaultConfig {
        minSdk = AndroidConfig.MinAppSdk
        missingDimensionStrategy("crypto", AndroidConfig.CryptoBackendFlavorDefault)
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
    }

    packaging {
        resources.pickFirsts += "META-INF/DEPENDENCIES"
        resources.pickFirsts += "META-INF/LICENSE.md"
        resources.pickFirsts += "META-INF/LICENSE-notice.md"
        resources.pickFirsts += "META-INF/INDEX.LIST"
        resources.pickFirsts += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    flavorDimensions += "environment"
    productFlavors {
        create(OSDimensions.Environment.Dev)
        create(OSDimensions.Environment.Store)
    }
}

hilt {
    enableAggregatingTask = true
}

val devImplementation: Configuration by configurations

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(platform(libs.compose.bom))
    implementation(platform(libs.lunabee.bom))

    ksp(libs.dagger.hilt.compiler)
    ksp(libs.lbcpresenter.hilt.ksp)

    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.core.splashscreen)
    implementation(libs.doubleratchet)
    implementation(libs.hilt.android)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.lbccore)
    implementation(libs.lbcore)
    implementation(libs.lbcpresenter.hilt)
    implementation(libs.lbloading.hilt)
    implementation(libs.lblogger)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.process.phoenix)

    implementation(projects.app.commonUi)
    implementation(projects.app.coreUi)
    implementation(projects.importExportAndroid)
    implementation(projects.oneSafe6KMP.domain)

    devImplementation(libs.accompanist.permissions)
    devImplementation(libs.android.material)
    devImplementation(libs.datastore.preferences)
    devImplementation(libs.kotlin.reflect)
    devImplementation(libs.play.services.base)
    devImplementation(projects.app.settings)
    devImplementation(projects.importExportDrive)
    devImplementation(projects.localAndroid)
    devImplementation(projects.oneSafe6KMP.bubblesDomain)
    devImplementation(projects.oneSafe6KMP.error)
    devImplementation(projects.oneSafe6KMP.messagingDomain)
    devImplementation(libs.room.ktx)
    devImplementation(libs.work.runtime)

    debugImplementation(libs.compose.ui.test.manifest)
    debugImplementation(libs.compose.ui.tooling)

    testImplementation(project(":common-test-robolectric"))
    testImplementation(libs.compose.ui.test.junit4)
    kspTest(libs.dagger.hilt.compiler)
    testImplementation(libs.datastore.preferences)
    testImplementation(libs.hilt.android.testing)
    testImplementation(projects.app.settings)
    testImplementation(projects.dependencyInjection.testComponent)
}

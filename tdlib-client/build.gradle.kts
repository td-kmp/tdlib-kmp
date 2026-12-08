import io.xbot.convention.TDLIB_ARTIFACT_PREFIX
import io.xbot.convention.configureTdlibPublishing

plugins {
    alias(libs.plugins.android.multiplatform.library)
    alias(libs.plugins.tdlib.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.tdlib.api)
}

kotlin {
    android {
        namespace = "io.xbot.tdlib.client"
    }

    jvm()
    iosX64()
    iosArm64()
    iosSimulatorArm64()
    macosArm64()
    tvosArm64()
    tvosSimulatorArm64()
    watchosArm64()
    watchosDeviceArm64()
    watchosSimulatorArm64()
    linuxX64()
    linuxArm64()
    mingwX64()
    js {
        browser()
        useEsModules()
    }
    wasmJs {
        browser()
    }

    sourceSets {
        commonMain.dependencies {
            api(projects.tdlib)
            api(libs.kotlinx.serialization.json)
            api(libs.kotlinx.coroutines.core)
        }
        webTest.dependencies {
            implementation(libs.kotlinx.browser)
            implementation(projects.tdlibWebWorkerTest)
        }
    }
}

configureTdlibPublishing(
    artifactId = "$TDLIB_ARTIFACT_PREFIX-client",
    pomName = "tdlib-kmp client",
)

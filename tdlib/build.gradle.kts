import io.xbot.convention.TDLIB_ARTIFACT_PREFIX
import io.xbot.convention.configureTdlibPublishing

plugins {
    alias(libs.plugins.android.multiplatform.library)
    alias(libs.plugins.tdlib.library)
    alias(libs.plugins.tdlib.convention)
}

kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    android {
        namespace = "io.xbot.tdlib"

        optimization {
            consumerKeepRules.apply {
                publish = true
                file("consumer-rules.pro")
            }
        }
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
            api(libs.kotlinx.coroutines.core)
        }
        webMain.dependencies {
            api(libs.kotlinx.browser)
        }
        jvmMain.dependencies {
            runtimeOnly(projects.tdlibJvmRuntime)
        }
        webTest.dependencies {
            implementation(projects.tdlibWebWorkerTest)
        }
    }
}

configureTdlibPublishing(
    artifactId = TDLIB_ARTIFACT_PREFIX,
    pomName = "tdlib-kmp",
)

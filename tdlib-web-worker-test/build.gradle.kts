// Not published: the worker this repository's web tests run on, and the sample for applications.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

kotlin {
    js {
        browser()
        useEsModules()
    }
    wasmJs {
        browser()
    }

    sourceSets {
        webMain.dependencies {
            api(libs.kotlinx.browser)
            npm("tdlib-worker", layout.projectDirectory.dir("web-worker").asFile)
        }
    }
}

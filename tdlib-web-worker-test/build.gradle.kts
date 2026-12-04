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
            // The worker's peer dependency: TDLib of the version td_api is generated for.
            npm(
                "@td-kmp/tdlib-wasm",
                providers.gradleProperty("tdlib.version").map { version ->
                    "https://github.com/td-kmp/td-pack/releases/download/v$version/tdlib-web.tgz"
                },
            )
        }
    }
}

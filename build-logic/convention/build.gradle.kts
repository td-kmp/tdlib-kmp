import org.gradle.initialization.DependenciesAccessors
import org.gradle.kotlin.dsl.support.serviceOf

plugins {
    `kotlin-dsl`
}

// Workaround: compileOnly, so the root's `apply false` keeps each plugin's version and modules can still `alias` them.
dependencies {
    compileOnly(libs.kotlin.gradle.plugin)
    compileOnly(libs.android.gradle.plugin)
    // Applied only through these plugins, never by a module, so it needs no apply false at the root.
    implementation(libs.vanniktech.maven.publish.plugin)
    // td-pack ships .tar.zst; Gradle's tarTree only knows gzip/bzip2.
    implementation(libs.aircompressor)
    implementation(libs.commons.compress)
    // Writes the generated td_api sources.
    implementation(libs.kotlinpoet)
    // Workaround: the version catalog's generated accessors, so the plugins read `libs` as build scripts do.
    gradle.serviceOf<DependenciesAccessors>().classes.asFiles.forEach {
        compileOnly(files(it.absolutePath))
    }
}

tasks.validatePlugins {
    enableStricterValidation = true
}

gradlePlugin {
    plugins {
        register("tdlibLibrary") {
            id = libs.plugins.tdlib.library.get().pluginId
            implementationClass = "TdlibLibraryPlugin"
        }
        register("tdlib") {
            id = libs.plugins.tdlib.convention.get().pluginId
            implementationClass = "TdlibConventionPlugin"
        }
        register("tdlibJvmRuntime") {
            id = libs.plugins.tdlib.jvm.runtime.asProvider().get().pluginId
            implementationClass = "TdlibJvmRuntimePlugin"
        }
        register("tdlibApi") {
            id = libs.plugins.tdlib.api.get().pluginId
            implementationClass = "TdlibApiPlugin"
        }
        register("tdlibJvmRuntimePlatform") {
            id = libs.plugins.tdlib.jvm.runtime.platform.get().pluginId
            implementationClass = "TdlibJvmRuntimePlatformPlugin"
        }
    }
}

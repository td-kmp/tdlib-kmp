package io.xbot.convention

import org.gradle.api.Project
import org.gradle.api.tasks.PathSensitivity
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.tasks.CInteropProcess

internal fun Project.configureNativeTarget(target: KotlinNativeTarget, natives: TdlibNatives) {
    val asset = target.konanTarget.tdpackAsset
    val extract = natives.extract(asset)
    val dir = natives.directory(asset).get().asFile

    val interop = target.compilations.getByName("main").cinterops.create("tdjson") {
        definitionFile.set(file("src/nativeInterop/cinterop/tdjson.def"))
        includeDirs(dir.resolve("include"))
        // Not `libraryPaths` in the .def: cinterop would record that absolute path in the klib manifest.
        extraOpts("-libraryPath", dir.resolve("lib").absolutePath)
    }
    tasks.withType(CInteropProcess::class.java).named { it == interop.interopProcessingTaskName }.configureEach {
        inputs.dir(extract.flatMap { it.outputDirectory })
            .withPropertyName("tdlibNatives")
            .withPathSensitivity(PathSensitivity.RELATIVE)
    }
}

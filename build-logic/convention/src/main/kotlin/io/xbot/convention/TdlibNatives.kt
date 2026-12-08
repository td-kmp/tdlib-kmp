package io.xbot.convention

import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.gradle.api.file.Directory
import org.gradle.api.file.FileCollection
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.TaskProvider
import org.gradle.kotlin.dsl.register

/** td-pack archives: from the "td-pack" Ivy repository, or from `-Ptdlib.packDir`. */
class TdlibNatives(private val project: Project) {

    private val packDir: Provider<String> = project.providers.gradleProperty("tdlib.packDir")

    private val extractTasks = mutableMapOf<String, TaskProvider<ExtractTdlibArchive>>()

    /** Where [extract] puts the archive [asset]. */
    fun directory(asset: String): Provider<Directory> = project.layout.buildDirectory.dir("tdlib-natives/$asset")

    fun extract(asset: String): TaskProvider<ExtractTdlibArchive> = extractTasks.getOrPut(asset) {
        project.tasks.register<ExtractTdlibArchive>("extract${asset.toTaskSuffix()}") {
            group = "tdlib"
            description = "Extracts the td-pack archive $asset"
            archive.from(archiveFiles(asset))
            outputDirectory.set(directory(asset))
        }
    }

    private fun archiveFiles(asset: String): FileCollection {
        val local = packDir.orNull ?: return project.tdpackRelease("tdpack${asset.toTaskSuffix()}", "tar.zst") { asset }
        return project.files(project.rootProject.file(local).resolve("$asset.tar.zst"))
    }
}

/**
 * A file of the td-pack release `tdlib.version` as a resolvable configuration; [asset] is given that version.
 * The "td-pack" Ivy repository in settings.gradle.kts serves the same group.
 */
fun Project.tdpackRelease(configuration: String, extension: String, asset: (version: String) -> String): Configuration =
    configurations.create(configuration) {
        isCanBeConsumed = false
        isCanBeResolved = true
        isTransitive = false
        dependencies.addLater(providers.gradleProperty("tdlib.version").map { version ->
            project.dependencies.create("$TDPACK_GROUP:${asset(version)}:$version@$extension")
        })
    }

private const val TDPACK_GROUP = "io.github.xephosbot.td-pack"

internal fun String.toTaskSuffix(): String =
    split('-', '_', '.').filter { it.isNotEmpty() }.joinToString("") { it.replaceFirstChar(Char::uppercase) }

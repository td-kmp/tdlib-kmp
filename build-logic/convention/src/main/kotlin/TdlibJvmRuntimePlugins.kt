import com.vanniktech.maven.publish.JavaLibrary
import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.MavenPublishBaseExtension
import com.vanniktech.maven.publish.MavenPublishBasePlugin
import com.vanniktech.maven.publish.SourcesJar
import io.xbot.convention.StageTdlibJvmNatives
import io.xbot.convention.TDLIB_ARTIFACT_PREFIX
import io.xbot.convention.TDLIB_JVM_TARGET
import io.xbot.convention.TdlibJvmPlatform
import io.xbot.convention.TdlibNatives
import io.xbot.convention.configureTdlibPublishing
import io.xbot.convention.runtimeVariant
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.component.SoftwareComponentFactory
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.create
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.named
import org.gradle.kotlin.dsl.register
import org.gradle.nativeplatform.MachineArchitecture
import org.gradle.nativeplatform.OperatingSystemFamily
import javax.inject.Inject

class TdlibJvmRuntimePlatformPlugin : Plugin<Project> {
    override fun apply(project: Project) = with(project) {
        val platform = TdlibJvmPlatform.byId(name)
        pluginManager.apply("java-library")
        pluginManager.apply(MavenPublishBasePlugin::class.java)

        extensions.configure<JavaPluginExtension> {
            sourceCompatibility = JavaVersion.toVersion(TDLIB_JVM_TARGET.target)
            targetCompatibility = JavaVersion.toVersion(TDLIB_JVM_TARGET.target)
        }

        val extract = TdlibNatives(this).extract(platform.tdpackAsset)
        val stage = tasks.register<StageTdlibJvmNatives>("stageTdlibJvmNatives") {
            group = "tdlib"
            description = "Lays out the ${platform.id} JNI library as jar resources"
            library.from(extract.map {
                it.outputDirectory.file("lib/${platform.libraryFile}")
            })
            resourceDir.set(platform.resourceDir)
            outputDirectory.set(layout.buildDirectory.dir("tdlib-jvm-resources"))
        }
        extensions.getByType<SourceSetContainer>().named("main") {
            resources.srcDir(stage)
        }
        // The module has no sources; a sources jar made from the source set would repeat the library, a resource.
        extensions.configure<MavenPublishBaseExtension> {
            configure(JavaLibrary(javadocJar = JavadocJar.Empty(), sourcesJar = SourcesJar.Empty()))
        }

        configureTdlibPublishing(
            artifactId = platform.artifactId,
            pomName = "tdlib-kmp JVM runtime for ${platform.id}",
        )
    }
}

// One variant per OS/arch, plus an attribute-less "all" one that Gradle prefers when the
// consumer requests no platform (skiko's skiko-awt-runtime scheme).
abstract class TdlibJvmRuntimePlugin @Inject constructor(
    private val componentFactory: SoftwareComponentFactory,
) : Plugin<Project> {
    override fun apply(project: Project) = with(project) {
        pluginManager.apply("base")
        pluginManager.apply("maven-publish")
        pluginManager.apply(MavenPublishBasePlugin::class.java)

        val component = componentFactory.adhoc("tdlibJvmRuntime")

        TdlibJvmPlatform.entries.forEach { platform ->
            val variant = runtimeVariant("${platform.id}RuntimeElements", listOf(platform)) {
                attribute(OperatingSystemFamily.OPERATING_SYSTEM_ATTRIBUTE, objects.named(platform.gradleOs))
                attribute(MachineArchitecture.ARCHITECTURE_ATTRIBUTE, objects.named(platform.gradleArch))
            }
            // No Maven scope: Maven cannot select by platform, the POM lists only the "all" variant.
            component.addVariantsFromConfiguration(variant) {}
        }
        val all = runtimeVariant("allRuntimeElements", TdlibJvmPlatform.entries) {}
        component.addVariantsFromConfiguration(all) { mapToMavenScope("runtime") }

        extensions.getByType<PublishingExtension>().publications.create<MavenPublication>("maven") {
            from(component)
        }
        configureTdlibPublishing(
            artifactId = "$TDLIB_ARTIFACT_PREFIX-jvm-runtime",
            pomName = "tdlib-kmp JVM runtime",
        )
    }
}

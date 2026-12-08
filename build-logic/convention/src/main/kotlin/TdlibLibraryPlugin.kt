import io.xbot.convention.TDLIB_JVM_TARGET
import io.xbot.convention.applyPlugin
import io.xbot.convention.applyTdlibHierarchy
import io.xbot.convention.configureAndroidTarget
import io.xbot.convention.libs
import io.xbot.convention.useHostJvmNativesInTests
import io.xbot.convention.withPlugin
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.ExperimentalJsTestDsl
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrTarget
import org.jetbrains.kotlin.gradle.targets.jvm.KotlinJvmTarget

/**
 * What the published library modules share. A module declares its own targets (and applies the Android plugin if it
 * has an Android target); this plugin declares none and only configures the ones it finds.
 */
class TdlibLibraryPlugin : Plugin<Project> {
    override fun apply(project: Project): Unit = with(project) {
        applyPlugin(libs.plugins.kotlin.multiplatform)
        applyPlugin(libs.plugins.vanniktech.maven.publish)

        val kotlin = extensions.getByType<KotlinMultiplatformExtension>()

        kotlin.explicitApi()
        kotlin.compilerOptions {
            freeCompilerArgs.add("-XXLanguage:+UnnamedLocalVariables")
        }
        kotlin.applyTdlibHierarchy()
        kotlin.sourceSets.named("commonTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
            }
        }

        kotlin.targets.withType<KotlinJvmTarget>().configureEach {
            compilerOptions {
                jvmTarget.set(TDLIB_JVM_TARGET)
                // jvmTarget is only the bytecode level; this also compiles against that JDK's API.
                freeCompilerArgs.add("-Xjdk-release=${TDLIB_JVM_TARGET.target}")
            }
        }
        useHostJvmNativesInTests()

        kotlin.targets.withType<KotlinJsIrTarget>().configureEach {
            // wasmJs keeps the default runner (Karma with webpack). With KGP 2.5.0 the Playwright one serves wasmJs
            // through an import map, which fails on the test worker's local npm package ("Module tdlib-worker
            // not found").
            if (platformType == KotlinPlatformType.js) {
                whenBrowserConfigured {
                    @OptIn(ExperimentalJsTestDsl::class)
                    test { chromium() }
                }
            }
        }

        withPlugin(libs.plugins.android.multiplatform.library) {
            configureAndroidTarget(kotlin)
        }
    }
}

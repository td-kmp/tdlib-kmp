import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import com.android.build.api.withAndroid
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.named
import org.gradle.kotlin.dsl.withType
import org.gradle.nativeplatform.MachineArchitecture
import org.gradle.nativeplatform.OperatingSystemFamily
import org.jetbrains.kotlin.gradle.ExperimentalJsTestDsl
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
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
        pluginManager.apply("org.jetbrains.kotlin.multiplatform")
        pluginManager.apply("com.vanniktech.maven.publish")

        val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")
        val kotlin = extensions.getByType<KotlinMultiplatformExtension>()

        kotlin.explicitApi()
        kotlin.applyTdlibHierarchy()
        kotlin.sourceSets.named("commonTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.findLibrary("kotlinx-coroutines-test").get())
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

        pluginManager.withPlugin("com.android.kotlin.multiplatform.library") {
            configureAndroidTarget(kotlin, libs)
        }
    }
}

/**
 * The default hierarchy, plus the two groups that follow how TDLib is reached:
 *
 * ```
 * common
 * ├── nonWeb           (TDLib linked into the process: NativeTdLib)
 * │   ├── jvmAndroid   (jvm + android — both use JNI)
 * │   └── native       (the default native → apple/linux/mingw tree)
 * └── web              (TDLib in a Web Worker: WorkerTdLib; js + wasmJs, a default group)
 * ```
 */
@OptIn(ExperimentalKotlinGradlePluginApi::class)
private fun KotlinMultiplatformExtension.applyTdlibHierarchy() = applyDefaultHierarchyTemplate {
    common {
        group("nonWeb") {
            group("jvmAndroid") {
                withJvm()
                withAndroid()
            }
            group("native")
        }
    }
}

private fun Project.configureAndroidTarget(kotlin: KotlinMultiplatformExtension, libs: VersionCatalog) {
    kotlin.targets.withType<KotlinMultiplatformAndroidLibraryTarget>().configureEach {
        compileSdk {
            version = release(libs.intVersion("android-compilesdk")) {
                minorApiLevel = libs.intVersion("android-compilesdk-minor")
            }
        }
        minSdk = libs.intVersion("android-minsdk")
        compilerOptions.jvmTarget.set(TDLIB_JVM_TARGET)

        withDeviceTestBuilder {
            sourceSetTreeName = "test"
        }.configure {
            instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
    }
    kotlin.sourceSets.named { it == "androidDeviceTest" }.configureEach {
        dependencies {
            implementation(libs.findLibrary("androidx-test-runner").get())
            implementation(libs.findLibrary("androidx-test-ext-junit").get())
        }
    }
}

// Without OS/arch attributes :tdlib-jvm-runtime resolves to every platform's jar.
private fun Project.useHostJvmNativesInTests() {
    val host = TdlibJvmPlatform.host()
    extensions.getByType<KotlinMultiplatformExtension>().targets.withType(KotlinJvmTarget::class.java).configureEach {
        configurations.named { it == "${name}TestRuntimeClasspath" }.configureEach {
            attributes {
                attribute(OperatingSystemFamily.OPERATING_SYSTEM_ATTRIBUTE, objects.named(host.gradleOs))
                attribute(MachineArchitecture.ARCHITECTURE_ATTRIBUTE, objects.named(host.gradleArch))
            }
        }
    }
}

private fun VersionCatalog.intVersion(alias: String): Int = findVersion(alias).get().requiredVersion.toInt()

package io.xbot.convention

import com.android.build.api.withAndroid
import org.gradle.api.Project
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.named
import org.gradle.nativeplatform.MachineArchitecture
import org.gradle.nativeplatform.OperatingSystemFamily
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.targets.jvm.KotlinJvmTarget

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
internal fun KotlinMultiplatformExtension.applyTdlibHierarchy() = applyDefaultHierarchyTemplate {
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

// Without OS/arch attributes :tdlib-jvm-runtime resolves to every platform's jar.
internal fun Project.useHostJvmNativesInTests() {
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

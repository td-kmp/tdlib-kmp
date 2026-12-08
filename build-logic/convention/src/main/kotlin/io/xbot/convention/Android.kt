package io.xbot.convention

import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import com.android.build.api.variant.KotlinMultiplatformAndroidComponentsExtension
import org.gradle.api.Project
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

internal fun Project.configureAndroidTarget(kotlin: KotlinMultiplatformExtension) {
    kotlin.targets.withType<KotlinMultiplatformAndroidLibraryTarget>().configureEach {
        compileSdk {
            version = release(libs.versions.android.compilesdk.get().toInt()) {
                minorApiLevel = libs.versions.android.minorsdk.get().toInt()
            }
        }
        minSdk = libs.versions.android.minsdk.get().toInt()
        compilerOptions.jvmTarget.set(TDLIB_JVM_TARGET)

        withDeviceTestBuilder {
            sourceSetTreeName = "test"
        }.configure {
            instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
    }
    kotlin.sourceSets.named { it == "androidDeviceTest" }.configureEach {
        dependencies {
            implementation(libs.androidx.test.runner)
            implementation(libs.androidx.test.ext.junit)
        }
    }
}

internal fun Project.configureAndroidJniLibs(natives: TdlibNatives) {
    // Registered outside the configure block: a task cannot be registered while another one is configured.
    val extracts = TDLIB_ANDROID_ABIS.map { natives.extract(androidTdpackAsset(it)) }
    val collect = tasks.register<CollectTdlibAndroidJniLibs>("collectTdlibAndroidJniLibs") {
        group = "tdlib"
        extracts.forEach { extract -> archives.from(extract.flatMap { it.outputDirectory }) }
        outputDirectory.set(layout.buildDirectory.dir("tdlib-jniLibs"))
    }
    extensions.getByType<KotlinMultiplatformAndroidComponentsExtension>().onVariants { variant ->
        variant.sources.jniLibs?.addGeneratedSourceDirectory(collect, CollectTdlibAndroidJniLibs::outputDirectory)
    }
}

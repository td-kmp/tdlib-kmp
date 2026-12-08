import io.xbot.convention.TdlibNatives
import io.xbot.convention.configureAndroidJniLibs
import io.xbot.convention.configureNativeTarget
import io.xbot.convention.libs
import io.xbot.convention.withPlugin
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.getByType
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

class TdlibConventionPlugin : Plugin<Project> {
    override fun apply(project: Project) = with(project) {
        val natives = TdlibNatives(this)
        val kotlin = extensions.getByType<KotlinMultiplatformExtension>()

        kotlin.targets.withType(KotlinNativeTarget::class.java).configureEach {
            configureNativeTarget(this, natives)
        }
        withPlugin(libs.plugins.android.multiplatform.library) {
            configureAndroidJniLibs(natives)
        }
    }
}

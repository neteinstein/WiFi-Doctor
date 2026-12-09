import org.neteinstein.wifidoctor.buildlogic.configureKotlinJvm
import org.neteinstein.wifidoctor.buildlogic.configureQuality
import org.neteinstein.wifidoctor.buildlogic.libs
import org.neteinstein.wifidoctor.buildlogic.pluginId
import org.gradle.api.Plugin
import org.gradle.api.Project

/** A pure Kotlin module with no Android framework dependency (fast JVM-only tests). */
class JvmLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply(libs.pluginId("kotlin-jvm"))
            configureKotlinJvm()
            configureQuality()
        }
    }
}

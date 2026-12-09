import com.android.build.api.dsl.ApplicationExtension
import org.neteinstein.wifidoctor.buildlogic.configureAndroidCompose
import org.neteinstein.wifidoctor.buildlogic.configureKotlinAndroid
import org.neteinstein.wifidoctor.buildlogic.configureQuality
import org.neteinstein.wifidoctor.buildlogic.libs
import org.neteinstein.wifidoctor.buildlogic.pluginId
import org.neteinstein.wifidoctor.buildlogic.version
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply(libs.pluginId("android-application"))
            pluginManager.apply(libs.pluginId("kotlin-compose"))

            extensions.configure<ApplicationExtension> {
                configureKotlinAndroid(this)
                configureAndroidCompose(this)
                defaultConfig.targetSdk = libs.version("targetSdk").toInt()
                // `:app:lintDebug` also lints every module the app depends on, in one report.
                lint.checkDependencies = true
            }
            configureQuality()
        }
    }
}

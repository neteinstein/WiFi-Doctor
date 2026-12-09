import com.android.build.api.dsl.LibraryExtension
import com.neteinstein.wifidoctor.buildlogic.configureKotlinAndroid
import com.neteinstein.wifidoctor.buildlogic.configureQuality
import com.neteinstein.wifidoctor.buildlogic.libs
import com.neteinstein.wifidoctor.buildlogic.pluginId
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class AndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply(libs.pluginId("android-library"))

            extensions.configure<LibraryExtension> {
                configureKotlinAndroid(this)
                defaultConfig.consumerProguardFiles("consumer-rules.pro")
                // Library modules are shrunk as part of the app; keep their own builds fast.
                buildTypes.getByName("release").isMinifyEnabled = false
            }
            configureQuality()
        }
    }
}

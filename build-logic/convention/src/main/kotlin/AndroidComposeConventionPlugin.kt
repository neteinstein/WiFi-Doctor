import com.android.build.api.dsl.LibraryExtension
import com.neteinstein.wifidoctor.buildlogic.configureAndroidCompose
import com.neteinstein.wifidoctor.buildlogic.libs
import com.neteinstein.wifidoctor.buildlogic.pluginId
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.getByType

/** Enables Jetpack Compose on an Android library module. */
class AndroidComposeConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply(libs.pluginId("wifidoctor-android-library"))
            pluginManager.apply(libs.pluginId("kotlin-compose"))
            configureAndroidCompose(extensions.getByType<LibraryExtension>())
        }
    }
}

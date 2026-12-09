import com.neteinstein.wifidoctor.buildlogic.libs
import com.neteinstein.wifidoctor.buildlogic.library
import com.neteinstein.wifidoctor.buildlogic.pluginId
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/**
 * A feature module: Compose UI + ViewModels (MVVM) + Koin, depending only on core modules.
 * Feature modules must never depend on each other; the :app module wires them together.
 */
class AndroidFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply(libs.pluginId("wifidoctor-android-compose"))
            pluginManager.apply(libs.pluginId("kotlin-serialization"))

            dependencies {
                add("implementation", project(":core:model"))
                add("implementation", project(":core:domain"))
                add("implementation", project(":core:designsystem"))
                add("implementation", project(":core:ui"))

                add("implementation", platform(libs.library("koin-bom")))
                add("implementation", libs.library("koin-androidx-compose"))
                add("implementation", libs.library("androidx-lifecycle-runtime-compose"))
                add("implementation", libs.library("androidx-lifecycle-viewmodel-compose"))
                add("implementation", libs.library("androidx-navigation3-runtime"))
                add("implementation", libs.library("kotlinx-serialization-core"))
                add("implementation", libs.library("kotlinx-coroutines-android"))

                add("testImplementation", project(":core:testing"))
                add("testImplementation", platform(libs.library("koin-bom")))
                add("testImplementation", libs.library("koin-test"))
            }
        }
    }
}

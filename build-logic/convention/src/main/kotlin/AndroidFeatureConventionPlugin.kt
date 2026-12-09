import com.neteinstein.wifidoctor.buildlogic.libs
import com.neteinstein.wifidoctor.buildlogic.library
import com.neteinstein.wifidoctor.buildlogic.pluginId
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.withType
import java.time.Duration

/**
 * A feature module: Compose UI + ViewModels (MVVM) + Koin, depending only on core modules.
 * Feature modules must never depend on each other; the :app module wires them together.
 */
class AndroidFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply(libs.pluginId("wifidoctor-android-compose"))
            pluginManager.apply(libs.pluginId("kotlin-serialization"))
            // Screenshot tests (Robolectric + Roborazzi): goldens live in src/test/screenshots;
            // `recordRoborazziDebug` re-records them, `verifyRoborazziDebug` compares (CI).
            pluginManager.apply(libs.pluginId("roborazzi"))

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
                add("testImplementation", project(":core:screenshot-testing"))
                // Registers the empty activity createComposeRule() hosts the screen under test in.
                add("debugImplementation", platform(libs.library("androidx-compose-bom")))
                add("debugImplementation", libs.library("androidx-compose-ui-test-manifest"))
            }

            tasks.withType<Test>().configureEach {
                // Robolectric's SDK 36 shadows reach into JDK internals.
                jvmArgs("--add-exports=java.base/jdk.internal.access=ALL-UNNAMED")
                // A hung Robolectric test fails the build instead of running until the CI job's limit.
                timeout.set(Duration.ofMinutes(15))
            }
        }
    }
}

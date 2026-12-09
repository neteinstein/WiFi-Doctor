import com.neteinstein.wifidoctor.buildlogic.configureCoverageFilters
import com.neteinstein.wifidoctor.buildlogic.libs
import com.neteinstein.wifidoctor.buildlogic.pluginId
import kotlinx.kover.gradle.plugin.dsl.KoverProjectExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/**
 * Applied to the root project: aggregates coverage of every module (declared with `kover(project)`
 * dependencies) and enforces the minimum line coverage gate used by CI.
 */
class CoverageConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply(libs.pluginId("kover"))
        extensions.configure<KoverProjectExtension> {
            configureCoverageFilters()
            reports {
                verify {
                    rule("Minimum line coverage") {
                        minBound(MIN_LINE_COVERAGE_PERCENT)
                    }
                }
            }
        }
    }

    private companion object {
        const val MIN_LINE_COVERAGE_PERCENT = 80
    }
}

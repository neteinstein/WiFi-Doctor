package com.neteinstein.wifidoctor.buildlogic

import kotlinx.kover.gradle.plugin.dsl.KoverProjectExtension
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.jlleitschuh.gradle.ktlint.KtlintExtension

/**
 * Applies ktlint (with Compose rules) and Kover (code coverage) to every module.
 */
internal fun Project.configureQuality() {
    pluginManager.apply(libs.pluginId("ktlint"))
    pluginManager.apply(libs.pluginId("kover"))

    extensions.configure<KtlintExtension> {
        version.set(libs.version("ktlint"))
        android.set(true)
        outputToConsole.set(true)
        ignoreFailures.set(false)
        filter {
            exclude { it.file.path.contains("/build/") }
        }
    }
    dependencies {
        add("ktlintRuleset", libs.library("compose-rules-ktlint"))
    }

    extensions.configure<KoverProjectExtension> {
        configureCoverageFilters()
    }
}

/**
 * Classes that cannot be meaningfully unit tested on the JVM (UI, DI wiring, generated code)
 * are excluded so the coverage metric reflects business logic.
 */
fun KoverProjectExtension.configureCoverageFilters() {
    reports {
        filters {
            excludes {
                annotatedBy(
                    "androidx.compose.runtime.Composable",
                    "androidx.compose.ui.tooling.preview.Preview",
                    "com.neteinstein.wifidoctor.core.model.ExcludeFromCoverage",
                )
                classes(
                    "*.BuildConfig",
                    "*.R",
                    "*.R$*",
                    "*ComposableSingletons*",
                    "*.di.*",
                    "*.component.*",
                    "*.theme.*",
                    "*Activity",
                    "*Activity$*",
                    "*Application",
                    "*Screen*",
                    "*\$serializer",
                    // Thin wrappers around framework services; covered by the mapper/repository tests instead.
                    "*.data.source.Android*",
                )
            }
        }
    }
}

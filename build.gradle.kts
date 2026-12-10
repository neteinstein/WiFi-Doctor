plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ktlint) apply false
    alias(libs.plugins.kover) apply false
    alias(libs.plugins.play.publisher) apply false
    alias(libs.plugins.roborazzi) apply false
    alias(libs.plugins.wifidoctor.coverage)
}

// Aggregated coverage report & verification (filters and the 80% gate live in the
// `wifidoctor.coverage` convention plugin):
//   ./gradlew koverXmlReport koverHtmlReport koverVerify
dependencies {
    kover(projects.app)
    kover(projects.core.model)
    kover(projects.core.domain)
    kover(projects.core.data)
    kover(projects.core.ui)
    kover(projects.feature.dashboard)
    kover(projects.feature.networks)
    kover(projects.feature.mynetworks)
    kover(projects.feature.settings)
    kover(projects.feature.tracker)
    kover(projects.feature.devices)
    kover(projects.feature.signal)
    kover(projects.feature.survey)
    kover(projects.feature.router)
}

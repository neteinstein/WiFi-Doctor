plugins {
    alias(libs.plugins.wifidoctor.android.compose)
}

android {
    namespace = "com.neteinstein.wifidoctor.core.screenshottesting"
}

// Test-only infrastructure, consumed with testImplementation by the feature modules.
dependencies {
    api(projects.core.ui)
    api(projects.core.testing)
    api(libs.robolectric)
    api(libs.roborazzi)
    api(libs.roborazzi.compose)
    api(libs.roborazzi.junit.rule)
    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.ui.test.junit4)
}

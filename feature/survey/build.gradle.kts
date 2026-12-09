plugins {
    alias(libs.plugins.wifidoctor.android.feature)
}

android {
    namespace = "org.neteinstein.wifidoctor.feature.survey"
}

dependencies {
    // The system photo picker, for the floor plan: no storage permission needed.
    implementation(libs.androidx.activity.compose)
}

plugins {
    alias(libs.plugins.wifidoctor.android.compose)
}

android {
    namespace = "com.neteinstein.wifidoctor.core.ui"
}

dependencies {
    api(projects.core.designsystem)
    api(projects.core.model)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)

    testImplementation(projects.core.testing)
}

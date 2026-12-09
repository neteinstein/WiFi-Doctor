plugins {
    alias(libs.plugins.wifidoctor.android.compose)
}

android {
    namespace = "org.neteinstein.wifidoctor.core.designsystem"
}

dependencies {
    api(libs.androidx.compose.animation)
    api(libs.androidx.compose.foundation)
    api(libs.androidx.compose.material3)
    api(libs.androidx.compose.material.icons.extended)
    api(libs.androidx.compose.ui)
    api(libs.androidx.compose.ui.graphics)
}

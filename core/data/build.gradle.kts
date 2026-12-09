plugins {
    alias(libs.plugins.wifidoctor.android.library)
}

android {
    namespace = "org.neteinstein.wifidoctor.core.data"
}

dependencies {
    api(projects.core.domain)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    implementation(platform(libs.koin.bom))
    implementation(libs.koin.android)

    testImplementation(projects.core.testing)
}

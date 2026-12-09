plugins {
    alias(libs.plugins.wifidoctor.jvm.library)
}

dependencies {
    testImplementation(libs.junit4)
    testImplementation(libs.kotlin.test)
}

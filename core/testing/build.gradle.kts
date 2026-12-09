plugins {
    alias(libs.plugins.wifidoctor.jvm.library)
}

dependencies {
    api(projects.core.model)
    api(projects.core.domain)
    api(libs.junit4)
    api(libs.kotlin.test)
    api(libs.kotlinx.coroutines.test)
    api(libs.turbine)
    api(libs.mockk)
}

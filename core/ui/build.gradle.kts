plugins {
    id("tromba.android.library")
    id("tromba.compose")
}

android {
    namespace = "pt.aguiarvieira.tromba.core.ui"
}

dependencies {
    api(projects.backend.api)
    api(projects.core.model)
    implementation(projects.core.designsystem)
    implementation(libs.coil.compose)
    implementation(libs.jsoup)
    implementation(libs.materialColorUtilities)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}

plugins {
    id("tromba.android.library")
    id("tromba.serialization")
    id("tromba.room")
}

android {
    namespace = "pt.aguiarvieira.tromba.core.data"
}

dependencies {
    api(projects.backend.api)
    api(projects.core.model)
    api(libs.kotlinx.coroutines.core)

    implementation(libs.androidx.sqlite.framework)
    implementation(libs.koin.android)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
}

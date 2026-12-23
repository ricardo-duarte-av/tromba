plugins {
    id("tromba.feature")
}

android {
    namespace = "pt.aguiarvieira.tromba.feature.notifications"
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.work.runtime)
    implementation(libs.coil.compose)
    implementation(libs.koin.android)
    implementation(libs.unifiedpush.connector)
    // Asks Play Services for pushes directly. There is no Firebase project and no relay behind it.
    implementation(libs.unifiedpush.embedded)
}

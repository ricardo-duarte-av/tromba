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
}

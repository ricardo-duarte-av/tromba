plugins {
    id("tromba.feature")
}

android {
    namespace = "pt.aguiarvieira.tromba.feature.account"
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(libs.coil.compose)
}

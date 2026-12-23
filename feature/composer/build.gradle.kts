plugins {
    id("tromba.feature")
}

android {
    namespace = "pt.aguiarvieira.tromba.feature.composer"
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(libs.coil.compose)

    testImplementation(libs.junit)
}

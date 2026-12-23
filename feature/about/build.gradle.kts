plugins {
    id("tromba.feature")
}

android {
    namespace = "pt.aguiarvieira.tromba.feature.about"
}

dependencies {
    implementation(libs.koin.android)
}

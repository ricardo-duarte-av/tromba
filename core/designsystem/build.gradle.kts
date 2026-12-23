plugins {
    id("tromba.android.library")
    id("tromba.compose")
}

android {
    namespace = "pt.aguiarvieira.tromba.core.designsystem"
}

dependencies {
    api(libs.compose.foundation)
    api(libs.compose.material3)
}

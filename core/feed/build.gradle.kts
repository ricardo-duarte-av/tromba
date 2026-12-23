plugins {
    id("tromba.android.library")
    id("tromba.compose")
}

android {
    namespace = "pt.aguiarvieira.tromba.core.feed"
}

dependencies {
    api(projects.core.data)
    implementation(projects.core.designsystem)
    implementation(projects.core.ui)
}

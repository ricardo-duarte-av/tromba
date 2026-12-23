plugins {
    id("tromba.android.library")
    id("tromba.compose")
}

dependencies {
    "implementation"(project(":core:data"))
    "implementation"(project(":core:designsystem"))
    "implementation"(project(":core:feed"))
    "implementation"(project(":core:ui"))
    "implementation"(libs.findLibrary("androidx-lifecycle-runtime-compose").get())
    "implementation"(libs.findLibrary("androidx-lifecycle-viewmodel-compose").get())
    "implementation"(libs.findLibrary("koin-compose").get())
}

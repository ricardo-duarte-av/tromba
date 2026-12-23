plugins {
    id("org.jetbrains.kotlin.plugin.serialization")
}

dependencies {
    "implementation"(libs.findLibrary("kotlinx-serialization-core").get())
}

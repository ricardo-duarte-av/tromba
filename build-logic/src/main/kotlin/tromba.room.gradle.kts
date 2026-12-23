// Apply after tromba.android.library.
plugins {
    id("com.google.devtools.ksp")
}

ksp {
    // Committed, so that migrations can be tested against every released version.
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    "implementation"(libs.findLibrary("androidx-room-runtime").get())
    "ksp"(libs.findLibrary("androidx-room-compiler").get())
}

// Both variants write the same schema file. Side by side, one can read what the other has only half written.
tasks.matching { it.name == "kspReleaseKotlin" }.configureEach { mustRunAfter("kspDebugKotlin") }

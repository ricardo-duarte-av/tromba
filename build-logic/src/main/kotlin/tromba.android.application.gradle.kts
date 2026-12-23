plugins {
    id("com.android.application")
    id("com.mikepenz.aboutlibraries.plugin.android")
    id("tromba.quality")
}

android {
    applyTrombaDefaults()
    defaultConfig.targetSdk = TARGET_SDK
}

// Writes R.raw.aboutlibraries: every library in the app with its licence.
aboutLibraries {
    collect {
        configPath = rootProject.file("config/aboutlibraries")
    }
}

plugins {
    id("com.android.application")
    id("tromba.quality")
}

android {
    applyTrombaDefaults()
    defaultConfig.targetSdk = TARGET_SDK
}

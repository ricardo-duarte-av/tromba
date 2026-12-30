plugins {
    id("tromba.android.application")
    id("tromba.compose")
    id("tromba.serialization")
}

fun git(vararg args: String): Provider<String> = providers.exec {
    commandLine("git", *args)
    isIgnoreExitValue = true
}.standardOutput.asText.map { it.trim() }

// Play needs an ever-increasing code. Release tags must sit on main, and CI must check out full history.
val gitVersionCode = git("rev-list", "--count", "HEAD").map { it.toIntOrNull() ?: 1 }
val gitVersionName =
    git("describe", "--tags", "--match", "v[0-9]*").zip(git("rev-parse", "--short", "HEAD")) { tag, sha ->
        if (tag.isNotEmpty()) tag.removePrefix("v") else "0.0.0-$sha"
    }

val uploadKeystore = providers.environmentVariable("TROMBA_KEYSTORE_FILE").filter { it.isNotBlank() }

android {
    namespace = "pt.aguiarvieira.tromba"

    // Lets people choose the language of the app in the system settings.
    androidResources.generateLocaleConfig = true

    defaultConfig {
        applicationId = "pt.aguiarvieira.tromba"
        versionCode = gitVersionCode.get()
        versionName = gitVersionName.get()
        // The app's own link scheme is its application ID: see LoginRedirect.
        manifestPlaceholders["loginScheme"] = applicationId!!
    }

    signingConfigs {
        if (uploadKeystore.isPresent) {
            create("upload") {
                storeFile = file(uploadKeystore.get())
                storePassword = providers.environmentVariable("TROMBA_KEYSTORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("TROMBA_KEY_ALIAS").get()
                keyPassword = providers.environmentVariable("TROMBA_KEY_PASSWORD").get()
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            manifestPlaceholders["loginScheme"] = "pt.aguiarvieira.tromba.debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Without the upload key the APK stays unsigned. -Ptromba.debugSignRelease makes it installable locally.
            signingConfig =
                when {
                    uploadKeystore.isPresent -> signingConfigs.getByName("upload")
                    providers.gradleProperty("tromba.debugSignRelease").isPresent -> signingConfigs.getByName("debug")
                    else -> null
                }
        }
    }
}

dependencies {
    implementation(projects.backend.mastodon)
    implementation(projects.core.data)
    implementation(projects.core.designsystem)
    implementation(projects.core.model)
    implementation(projects.core.ui)
    implementation(projects.feature.about)
    implementation(projects.feature.account)
    implementation(projects.feature.admin)
    implementation(projects.feature.auth)
    implementation(projects.feature.composer)
    implementation(projects.feature.explore)
    implementation(projects.feature.moderation)
    implementation(projects.feature.notifications)
    implementation(projects.feature.post)
    implementation(projects.feature.profile)
    implementation(projects.feature.settings)
    implementation(projects.feature.timeline)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.work.runtime)
    implementation(libs.compose.material3.adaptive)
    implementation(libs.compose.material3.adaptive.navigation3)
    implementation(libs.compose.material3.navigationSuite)
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.coil.network.ktor)
    implementation(libs.coil.video)
    implementation(libs.koin.android)
    implementation(libs.koin.compose)
    implementation(libs.ktor.client.okhttp)

    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.unifiedpush.connector)
    debugImplementation(libs.compose.ui.test.manifest)
}

import com.android.build.api.dsl.CommonExtension

// Apply after tromba.android.application or tromba.android.library.
plugins {
    id("org.jetbrains.kotlin.plugin.compose")
}

extensions.configure<CommonExtension>("android") {
    buildFeatures.compose = true
}

// ./gradlew assembleRelease -Ptromba.composeReports writes stability reports to build/compose.
if (providers.gradleProperty("tromba.composeReports").isPresent) {
    composeCompiler {
        reportsDestination = layout.buildDirectory.dir("compose")
        metricsDestination = layout.buildDirectory.dir("compose")
    }
}

dependencies {
    val bom = platform(libs.findLibrary("compose-bom").get())
    "implementation"(bom)
    "testImplementation"(bom)
    "debugImplementation"(bom)
    "implementation"(libs.findLibrary("compose-ui-tooling-preview").get())
    "debugImplementation"(libs.findLibrary("compose-ui-tooling").get())
}

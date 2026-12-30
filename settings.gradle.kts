pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

rootProject.name = "tromba"

include(":app")
include(":backend:api")
include(":backend:mastodon")
include(":core:data")
include(":core:designsystem")
include(":core:feed")
include(":core:model")
include(":core:ui")
include(":feature:about")
include(":feature:account")
include(":feature:admin")
include(":feature:auth")
include(":feature:composer")
include(":feature:explore")
include(":feature:moderation")
include(":feature:notifications")
include(":feature:post")
include(":feature:profile")
include(":feature:settings")
include(":feature:timeline")

plugins {
    id("org.jlleitschuh.gradle.ktlint")
}

ktlint {
    version = libs.findVersion("ktlint").get().requiredVersion
    filter {
        exclude { "/build/" in it.file.invariantSeparatorsPath }
    }
}

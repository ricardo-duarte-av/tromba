plugins {
    id("tromba.kotlin.library")
    id("tromba.serialization")
}

dependencies {
    api(projects.core.model)
}

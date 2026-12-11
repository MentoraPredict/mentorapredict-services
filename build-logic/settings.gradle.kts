pluginManagement {
    // Build-logic plugins resolve from Maven Central first: it is the canonical source of the
    // Kotlin artifacts that `kotlin-dsl` needs, and the portal only proxies them. Its copy kept by
    // Google goes before: Maven Central answers 429 to the shared machines of GitHub.
    repositories {
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}

rootProject.name = "build-logic"

// build-logic reads the same version catalog as the rest of the repository.
dependencyResolutionManagement {
    repositories {
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}

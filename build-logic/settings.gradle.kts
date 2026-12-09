pluginManagement {
    // Build-logic plugins resolve from Maven Central first: it is the canonical source of the
    // Kotlin artifacts that `kotlin-dsl` needs, and the portal only proxies them.
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}

rootProject.name = "build-logic"

// build-logic reads the same version catalog as the rest of the repository.
dependencyResolutionManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}

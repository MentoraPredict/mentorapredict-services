plugins {
    java
}

repositories {
    maven("https://maven-central.storage-download.googleapis.com/maven2/")
    mavenCentral()
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

dependencies {
    testCompileOnly(libs.jspecify)
    testImplementation(project(":services:academic-service"))
    testImplementation(project(":services:people-service"))
    testImplementation(
        project(mapOf("path" to ":services:academic-service", "configuration" to "integrationTestFixtures"))
    )
}

tasks.test {
    useJUnitPlatform()
    include("**/*IT.class")
}

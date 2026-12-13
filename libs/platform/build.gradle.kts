import org.springframework.boot.gradle.plugin.SpringBootPlugin

plugins {
    id("mentora.biblioteca")
    // The fake PermissionEvaluator that the tests of the services use.
    `java-test-fixtures`
}

// Only the permission package uses these. They are compileOnly so that no service gets Spring,
// Spring Security or Jackson by depending on this library: the services that turn the permission
// evaluator on already have them.
val permissionLibraries =
    listOf(
        "org.springframework.boot:spring-boot-autoconfigure",
        "org.springframework.security:spring-security-oauth2-jose",
        "org.springframework.security:spring-security-oauth2-resource-server",
        "tools.jackson.core:jackson-databind",
    )

dependencies {
    // Only the BOM of Spring Boot, for the versions.
    compileOnly(platform(SpringBootPlugin.BOM_COORDINATES))
    permissionLibraries.forEach {
        compileOnly(it)
        testImplementation(it)
    }
    testImplementation("org.springframework.boot:spring-boot-test")
    testFixturesCompileOnly(libs.jspecify)
}

dependencies {
    implementation(platform(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES))
    implementation("org.springframework:spring-jdbc")
}

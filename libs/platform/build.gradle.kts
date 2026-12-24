import org.springframework.boot.gradle.plugin.SpringBootPlugin

plugins {
    id("mentora.biblioteca")
    // The fake PermissionEvaluator that the tests of the services use.
    `java-test-fixtures`
}

// Only the permission, authorization and logging packages use these and the ones below. They are compileOnly so
// that no service gets Spring, Spring Security, servlet classes or Jackson by depending on this
// library: the services that turn those features on already have them.
val permissionLibraries =
    listOf(
        "org.springframework.boot:spring-boot-autoconfigure",
        "org.springframework.security:spring-security-oauth2-jose",
        "org.springframework.security:spring-security-oauth2-resource-server",
        "tools.jackson.core:jackson-databind",
    )

// The checks of the authorization state: the security filter chain they are added to and Valkey.
val authorizationLibraries =
    listOf(
        "org.springframework.security:spring-security-config",
        "org.springframework.security:spring-security-web",
        "io.lettuce:lettuce-core",
    )

// The correlation filter of a servlet service. tomcat-embed-core brings jakarta.servlet.
val loggingLibraries =
    listOf(
        "org.slf4j:slf4j-api",
        "org.springframework:spring-web",
        "org.apache.tomcat.embed:tomcat-embed-core",
    )

// The services do not get the annotations of Tomcat either, so they are not downloaded for this.
configurations.configureEach {
    exclude(group = "org.apache.tomcat", module = "tomcat-annotations-api")
}

dependencies {
    // Only the BOM of Spring Boot, for the versions.
    compileOnly(platform(SpringBootPlugin.BOM_COORDINATES))
    (permissionLibraries + authorizationLibraries + loggingLibraries).forEach {
        compileOnly(it)
        testImplementation(it)
    }
    // Mock JDBC objects for the JDBC adapters.
    testImplementation("org.mockito:mockito-core")
    // Mock requests, and a logging implementation that keeps the MDC.
    testImplementation("org.springframework:spring-test")
    testImplementation("ch.qos.logback:logback-classic")
    testImplementation("org.springframework.boot:spring-boot-test")
    testFixturesCompileOnly(libs.jspecify)
    // The helper that calls every route of a service, for the tests of its protection.
    testFixturesCompileOnly(platform(SpringBootPlugin.BOM_COORDINATES))
    testFixturesCompileOnly("org.springframework:spring-test")
    testFixturesCompileOnly("org.springframework:spring-webmvc")
    testFixturesCompileOnly("org.apache.tomcat.embed:tomcat-embed-core")
    compileOnly(libs.spotbugs.annotations)
    testCompileOnly(libs.spotbugs.annotations)
}

dependencies {
    implementation(platform(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES))
    implementation("org.springframework:spring-jdbc")
    // Only the API: without the OpenTelemetry agent it does nothing.
    implementation("io.opentelemetry:opentelemetry-api")
    // Retry and circuit breaker of the permission query. Not compileOnly, so that a service that
    // turns permissions on does not have to declare them.
    implementation(libs.resilience4j.circuitbreaker)
    implementation(libs.resilience4j.retry)
}

dependencies {
    implementation(platform(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES))
    implementation("org.springframework:spring-jdbc")
    testImplementation("org.mockito:mockito-core")
}

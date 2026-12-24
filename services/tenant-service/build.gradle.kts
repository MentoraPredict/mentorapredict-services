plugins {
    id("mentora.servicio")
    id("mentora.openapi")
}

// NullAway checks the whole service, so no package needs a package-info.java. The classes that the
// OpenAPI generator writes are not ours to annotate.
extra["mentora.nullaway.annotatedPackages"] = "ec.edu.mentora.tenant"
extra["mentora.nullaway.unannotatedPackages"] =
    "ec.edu.mentora.tenant.interfaces.rest.api,ec.edu.mentora.tenant.interfaces.rest.model"

dependencies {
    compileOnly(libs.spotbugs.annotations)
    testCompileOnly(libs.spotbugs.annotations)
    "integrationTestCompileOnly"(libs.spotbugs.annotations)
    implementation(project(":libs:platform"))
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-kafka")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
    implementation(libs.springdoc.webmvc.ui)
    // Reads the installation that identity-service publishes and writes the state of the
    // institution, both in the Valkey of the authorization state.
    implementation("io.lettuce:lettuce-core")
    implementation(libs.resilience4j.circuitbreaker)
    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    // Security: raises the compression libraries of the Kafka client. Remove them, with their
    // entries of the catalog, when Spring Boot brings these versions or later ones.
    constraints {
        runtimeOnly(libs.lz4.java)
        runtimeOnly(libs.snappy.java)
    }

    testImplementation(project(":libs:arch-rules"))
    testImplementation(testFixtures(project(":libs:platform")))
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-test")
}

// Contract first: see mentora.openapi.
openApiGenerate {
    apiPackage = "ec.edu.mentora.tenant.interfaces.rest.api"
    modelPackage = "ec.edu.mentora.tenant.interfaces.rest.model"
    // The controllers choose the status of each answer, and springdoc publishes the contract.
    configOptions.put("useResponseEntity", "true")
    configOptions.put("documentationProvider", "springdoc")
    configOptions.put("annotationLibrary", "swagger2")
}

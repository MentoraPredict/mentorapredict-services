plugins {
    id("mentora.servicio")
    id("mentora.openapi")
}

dependencies {
    implementation(project(":libs:platform"))
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-kafka")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
    implementation(libs.springdoc.webmvc.ui)
    // Writes the state the API Gateway authorizer reads from Valkey.
    implementation("io.lettuce:lettuce-core")
    // Spring Security hashes passwords with Argon2id through BouncyCastle.
    runtimeOnly(libs.bouncycastle.provider)
    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    testImplementation(project(":libs:arch-rules"))
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-test")
}

// Contract first: see mentora.openapi.
openApiGenerate {
    apiPackage = "ec.edu.mentora.idn.interfaces.rest.api"
    modelPackage = "ec.edu.mentora.idn.interfaces.rest.model"
    // The controllers choose the status of each answer, and springdoc publishes the contract.
    configOptions.put("useResponseEntity", "true")
    configOptions.put("documentationProvider", "springdoc")
    configOptions.put("annotationLibrary", "swagger2")
}

// Route tests mock the use cases and drive the HTTP API, so each one names more types than a
// production class. Production code keeps the default limit.
tasks.named<Checkstyle>("checkstyleTest") {
    configProperties =
        mapOf(
            "max.parameters" to "4",
            "max.class.fan.out" to "15",
        )
}

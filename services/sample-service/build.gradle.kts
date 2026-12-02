plugins {
    id("mentora.servicio")
    id("mentora.openapi")
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    // Validates the requests with the constraints of the OpenAPI contract.
    implementation("org.springframework.boot:spring-boot-starter-validation")
    // Health checks for the platform (liveness and readiness).
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    // PostgreSQL, with Flyway applying the migrations of src/main/resources/db/migration at startup.
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    // A service may depend on libs/* only (rule H4).
    testImplementation(project(":libs:arch-rules"))
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")

    // The integration tests (./gradlew integrationTest) also use Kafka. Its client is only on their
    // classpath: move it to `implementation` when the service uses Kafka.
    "integrationTestImplementation"("org.springframework.boot:spring-boot-starter-kafka")
}

// Contract first: see mentora.openapi.
openApiGenerate {
    apiPackage = "ec.edu.mentora.sample.interfaces.rest.api"
    modelPackage = "ec.edu.mentora.sample.interfaces.rest.model"
}

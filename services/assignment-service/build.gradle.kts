plugins {
    id("mentora.servicio")
    id("mentora.openapi")
}

dependencies {
    compileOnly(libs.spotbugs.annotations)
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-jooq")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-kafka")
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
    // Token-state checks against Valkey; the platform authorization auto-configuration needs
    // Lettuce on the runtime classpath.
    implementation("io.lettuce:lettuce-core")
    implementation(project(":libs:platform"))
    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    // Security: raises the compression libraries of the Kafka client. Remove them, with their
    // entries of the catalog, when Spring Boot brings these versions or later ones.
    constraints {
        runtimeOnly(libs.lz4.java)
        runtimeOnly(libs.snappy.java)
    }

    testCompileOnly(libs.spotbugs.annotations)
    testImplementation(project(":libs:arch-rules"))
    testImplementation(testFixtures(project(":libs:platform")))
    testImplementation(project(":libs:testing"))
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-test")
}

// Contract first: see mentora.openapi. Creation answers 201/200, so the generated signatures need
// ResponseEntity.
openApiGenerate {
    apiPackage = "ec.edu.mentora.assignment.interfaces.rest.api"
    modelPackage = "ec.edu.mentora.assignment.interfaces.rest.model"
    configOptions.put("useResponseEntity", "true")
}

tasks.named<Checkstyle>("checkstyleTest") {
    configProperties =
        mapOf(
            "max.parameters" to "6",
            "max.class.fan.out" to "24",
        )
}

spotbugs {
    excludeFilter.set(file("config/spotbugs-exclude.xml"))
}

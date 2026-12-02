plugins {
    id("mentora.servicio")
    alias(libs.plugins.openapi.generator)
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
    // Spring Security hashes passwords with Argon2id through BouncyCastle.
    runtimeOnly(libs.bouncycastle.provider)
    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    testImplementation(project(":libs:arch-rules"))
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-test")
}

// Contract first: the server interfaces and DTOs are generated from the contract of this service.
val generatedOpenApi = layout.buildDirectory.dir("generated/openapi")
val contract = rootProject.file("libs/contracts/openapi/identity-service.yaml")

openApiGenerate {
    generatorName = "spring"
    // Passed as a file URI: with a plain path, resolving the $ref of an OpenAPI 3.1 contract fails
    // when a folder name has spaces.
    remoteInputSpec = contract.toURI().toString()
    outputDir = generatedOpenApi
    apiPackage = "ec.edu.mentora.idn.interfaces.rest.api"
    modelPackage = "ec.edu.mentora.idn.interfaces.rest.model"
    cleanupOutput = true
    // Only interfaces and models, no supporting files.
    globalProperties = mapOf("apis" to "", "models" to "")
    configOptions =
        mapOf(
            "interfaceOnly" to "true",
            "skipDefaultInterface" to "true",
            "useResponseEntity" to "true",
            "useSpringBoot4" to "true",
            "useJackson3" to "true",
            // Nullability with JSpecify, as in our code; Spring's own annotation is deprecated.
            "useJspecify" to "true",
            "useBeanValidation" to "true",
            "useTags" to "true",
            "openApiNullable" to "false",
            "documentationProvider" to "springdoc",
            "annotationLibrary" to "swagger2",
            "hideGenerationTimestamp" to "true",
        )
}

sourceSets.main {
    java.srcDir(generatedOpenApi.map { it.dir("src/main/java") })
}

// With a URI the plugin does not watch the file, so it is declared here: editing the contract
// generates the code again.
tasks.named("openApiGenerate") { inputs.file(contract) }

tasks.named("compileJava") { dependsOn(tasks.named("openApiGenerate")) }

// The quality tools check our code, not the generated one.
tasks.withType<Checkstyle>().configureEach {
    exclude { it.file.invariantSeparatorsPath.contains("/build/generated/") }
}

spotbugs {
    excludeFilter = rootProject.file("config/spotbugs/generated-exclude.xml")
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

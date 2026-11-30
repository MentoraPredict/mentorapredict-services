plugins {
    id("mentora.servicio")
    alias(libs.plugins.openapi.generator)
}

dependencies {
    implementation(project(":libs:platform"))
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-oauth2-resource-server")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-kafka")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    testImplementation(project(":libs:arch-rules"))
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.security:spring-security-test")
}

val generatedOpenApi = layout.buildDirectory.dir("generated/openapi")
val contract = rootProject.file("libs/contracts/openapi/people-service.yaml")

openApiGenerate {
    generatorName = "spring"
    remoteInputSpec = contract.toURI().toString()
    outputDir = generatedOpenApi
    apiPackage = "ec.edu.mentora.peo.interfaces.rest.api"
    modelPackage = "ec.edu.mentora.peo.interfaces.rest.model"
    cleanupOutput = true
    globalProperties = mapOf("apis" to "", "models" to "")
    configOptions =
        mapOf(
            "interfaceOnly" to "true",
            "skipDefaultInterface" to "true",
            "useResponseEntity" to "false",
            "useSpringBoot4" to "true",
            "useJackson3" to "true",
            "useJspecify" to "true",
            "useBeanValidation" to "true",
            "useTags" to "true",
            "openApiNullable" to "false",
            "documentationProvider" to "none",
            "annotationLibrary" to "none",
            "hideGenerationTimestamp" to "true",
        )
}

sourceSets.main {
    java.srcDir(generatedOpenApi.map { it.dir("src/main/java") })
}

tasks.named("openApiGenerate") { inputs.file(contract) }
tasks.named("compileJava") { dependsOn(tasks.named("openApiGenerate")) }

tasks.withType<Checkstyle>().configureEach {
    exclude { it.file.invariantSeparatorsPath.contains("/build/generated/") }
}

spotbugs {
    excludeFilter = rootProject.file("config/spotbugs/generated-exclude.xml")
}

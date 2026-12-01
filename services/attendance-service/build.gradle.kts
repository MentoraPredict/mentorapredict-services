plugins {
    id("mentora.servicio")
    alias(libs.plugins.openapi.generator)
}

dependencies {
    compileOnly("com.github.spotbugs:spotbugs-annotations:4.10.5")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-jooq")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-oauth2-resource-server")
    implementation(platform("software.amazon.awssdk:bom:2.31.54"))
    implementation("software.amazon.awssdk:s3")
    implementation(project(":libs:platform"))
    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")
    testImplementation(project(":libs:arch-rules"))
    testImplementation(project(":libs:testing"))
}

val generatedOpenApi = layout.buildDirectory.dir("generated/openapi")
val contract = rootProject.file("libs/contracts/openapi/attendance-service.yaml")

openApiGenerate {
    generatorName = "spring"
    remoteInputSpec = contract.toURI().toString()
    outputDir = generatedOpenApi.get().asFile.absolutePath
    apiPackage = "ec.edu.mentora.attendance.interfaces.rest"
    modelPackage = "ec.edu.mentora.attendance.interfaces.rest.model"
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

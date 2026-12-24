plugins {
    id("mentora.openapi")
}

springBoot { mainClass = "ec.edu.mentora.peo.PeopleApplication" }

dependencies {
    implementation(platform(libs.aws.sdk.bom))
    implementation("software.amazon.awssdk:secretsmanager")
    constraints {
        implementation(libs.lz4.java)
        implementation(libs.snappy.java)
    }
    implementation(project(":libs:platform"))
    // Reads the authorization state that every request with a token is checked against.
    implementation("io.lettuce:lettuce-core")
    implementation(project(":libs:contracts"))
    implementation(libs.grpc.netty.shaded)
    compileOnly(libs.spotbugs.annotations)
    testCompileOnly(libs.spotbugs.annotations)
    "integrationTestCompileOnly"(libs.spotbugs.annotations)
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
    testImplementation(testFixtures(project(":libs:platform")))
    testImplementation("io.grpc:grpc-inprocess:${libs.versions.grpc.get()}")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.security:spring-security-test")
}

openApiGenerate {
    apiPackage = "ec.edu.mentora.peo.interfaces.rest.api"
    modelPackage = "ec.edu.mentora.peo.interfaces.rest.model"
}

tasks.register<JavaExec>("verificarContratoAvroPeo") {
    group = "verification"
    description = "Contrasta eventos PEO reales con el IDL Avro y escenarios de evolución."
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass = "ec.edu.mentora.peo.ValidacionAvroPeoPrueba"
    workingDir = rootProject.projectDir
    val avroTools = providers.gradleProperty("avroToolsJar")
    val python = providers.gradleProperty("pythonExecutable").orElse("python3")
    doFirst {
        args(python.get(), avroTools.orNull ?: error("Indique -PavroToolsJar con la ruta de Avro Tools"))
    }
}

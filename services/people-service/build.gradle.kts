plugins {
    id("mentora.openapi")
}

springBoot { mainClass = "ec.edu.mentora.peo.PeopleApplication" }

dependencies {
    implementation(platform(libs.aws.sdk.bom))
    implementation("software.amazon.awssdk:secretsmanager")
    constraints {
        implementation("at.yawk.lz4:lz4-java:1.11.4")
        implementation("org.xerial.snappy:snappy-java:1.1.10.9")
    }
    implementation(project(":libs:platform"))
    implementation(project(":libs:contracts"))
    implementation(libs.grpc.netty.shaded)
    compileOnly("com.github.spotbugs:spotbugs-annotations:4.9.4")
    testCompileOnly("com.github.spotbugs:spotbugs-annotations:4.9.4")
    "integrationTestCompileOnly"("com.github.spotbugs:spotbugs-annotations:4.9.4")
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

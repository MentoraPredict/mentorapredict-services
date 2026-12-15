plugins {
    id("mentora.servicio")
}

springBoot { mainClass = "ec.edu.mentora.aca.AcademicApplication" }

dependencies {
    constraints {
        implementation("at.yawk.lz4:lz4-java:1.11.4")
        implementation("org.xerial.snappy:snappy-java:1.1.10.9")
    }
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-kafka")
    implementation(project(":libs:platform"))
    implementation(project(":libs:contracts"))
    implementation(libs.grpc.netty.shaded)
    implementation(libs.grpc.protobuf)
    implementation(libs.grpc.stub)
    implementation("org.springframework.security:spring-security-oauth2-jose")
    implementation("io.grpc:grpc-services:${libs.versions.grpc.get()}")
    compileOnly("com.github.spotbugs:spotbugs-annotations:4.9.4")
    "integrationTestCompileOnly"("com.github.spotbugs:spotbugs-annotations:4.9.4")
    "integrationTestImplementation"("org.apache.avro:avro:1.12.2")
    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    testImplementation(project(":libs:arch-rules"))
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
}

// Test-only fixture artifact for the separate cross-service verification project.
val integrationTestFixturesJar by tasks.registering(Jar::class) {
    archiveClassifier = "integration-test-fixtures"
    from(sourceSets["integrationTest"].output)
}

val integrationTestFixtures by configurations.creating {
    isCanBeResolved = false
    isCanBeConsumed = true
    extendsFrom(
        configurations["integrationTestImplementation"],
        configurations["integrationTestRuntimeOnly"],
    )
}

artifacts {
    add(integrationTestFixtures.name, integrationTestFixturesJar)
}

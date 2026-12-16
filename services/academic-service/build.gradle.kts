plugins {
    id("mentora.servicio")
}

springBoot { mainClass = "ec.edu.mentora.aca.AcademicApplication" }

dependencies {
    constraints {
        implementation(libs.lz4.java)
        implementation(libs.snappy.java)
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
    compileOnly(libs.spotbugs.annotations)
    "integrationTestCompileOnly"(libs.spotbugs.annotations)
    "integrationTestImplementation"(libs.avro)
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

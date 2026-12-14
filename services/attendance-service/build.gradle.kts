import org.gradle.testing.jacoco.tasks.JacocoCoverageVerification

plugins {
    id("mentora.servicio")
}

dependencies {
    compileOnly(libs.spotbugs.annotations)
    "integrationTestCompileOnly"(libs.spotbugs.annotations)
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-jooq")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-kafka")
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
    implementation(project(":libs:platform"))
    // The internal gRPC contract and the generated stubs shared with classroom-service.
    implementation(project(":libs:contracts"))
    implementation(libs.grpc.netty.shaded)
    implementation(libs.grpc.protobuf)
    implementation(libs.grpc.stub)
    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    // Security: raises the compression libraries of the Kafka client. Remove them, with their
    // entries of the catalog, when Spring Boot brings these versions or later ones.
    constraints {
        runtimeOnly(libs.lz4.java)
        runtimeOnly(libs.snappy.java)
    }

    testImplementation(project(":libs:arch-rules"))
    testImplementation(project(":libs:testing"))
    // Actuator metrics are exercised over the web layer by the outbox integration test.
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
}


// MPC-418: enforce the minimum line coverage on the ATT domain model only.
val domainCoverageVerification =
    tasks.register<JacocoCoverageVerification>("jacocoDomainCoverageVerification") {
        group = "verification"
        description = "Verifies at least 80% line coverage for the ATT domain package."
        dependsOn(tasks.named("test"))
        executionData(tasks.named("test").get())
        classDirectories.setFrom(
            sourceSets.main.get().output.classesDirs.asFileTree.matching {
                include("ec/edu/mentora/attendance/domain/**")
            },
        )
        violationRules {
            rule {
                limit {
                    counter = "LINE"
                    value = "COVEREDRATIO"
                    minimum = "0.80".toBigDecimal()
                }
            }
        }
    }

tasks.named("check") {
    dependsOn(domainCoverageVerification)
}

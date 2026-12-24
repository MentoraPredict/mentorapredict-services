import net.ltgt.gradle.errorprone.errorprone
import org.springframework.boot.gradle.plugin.SpringBootPlugin

import org.gradle.testing.jacoco.tasks.JacocoCoverageVerification

plugins {
    id("mentora.servicio")
    id("mentora.openapi")
}

// Generated jOOQ sources are committed under src/jooq/java so the normal build needs no database.
sourceSets {
    main {
        java.srcDir("src/jooq/java")
    }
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
    implementation("org.springframework.boot:spring-boot-starter-data-redis")
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
    implementation(project(":libs:platform"))
    // The internal attendance contract and the generated stubs shared with attendance-service.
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

    testCompileOnly(libs.spotbugs.annotations)
    testImplementation(project(":libs:arch-rules"))
    testImplementation(testFixtures(project(":libs:platform")))
    testImplementation(project(":libs:testing"))
    testImplementation("org.awaitility:awaitility")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-test")

    "integrationTestCompileOnly"(libs.spotbugs.annotations)
    "integrationTestImplementation"("org.springframework.boot:spring-boot-starter-webmvc-test")
    "integrationTestImplementation"("org.springframework.boot:spring-boot-starter-security-test")
}

// Contract first: see mentora.openapi.
openApiGenerate {
    apiPackage = "ec.edu.mentora.classroom.interfaces.rest.api"
    modelPackage = "ec.edu.mentora.classroom.interfaces.rest.model"
    // Creation answers 201 for a new classroom and 200 for an idempotent retry.
    configOptions.put("useResponseEntity", "true")
}

// Code generation is not part of the build: it needs Docker and only runs when the schema
// changes. `./gradlew :services:classroom-service:generateJooq` rewrites src/jooq/java.
val jooqGen: SourceSet = sourceSets.create("jooqGen")

configurations["jooqGenImplementation"].extendsFrom(configurations["testImplementation"])

dependencies {
    "jooqGenImplementation"(platform(SpringBootPlugin.BOM_COORDINATES))
    "jooqGenImplementation"(platform(libs.testcontainers.bom))
    "jooqGenImplementation"("org.jooq:jooq-codegen")
    "jooqGenImplementation"("org.flywaydb:flyway-core")
    "jooqGenImplementation"("org.flywaydb:flyway-database-postgresql")
    "jooqGenImplementation"("org.postgresql:postgresql")
    "jooqGenImplementation"("org.testcontainers:testcontainers-postgresql")
}

tasks.register<JavaExec>("generateJooq") {
    group = "build"
    description = "Regenerates the jOOQ classes of the AUL schema (needs Docker)."
    classpath = jooqGen.runtimeClasspath
    mainClass.set("ec.edu.mentora.classroom.jooq.AulJooqGenerator")
}

// Generated code is not ours to format, lint or analyse.
tasks.withType<Checkstyle>().configureEach {
    exclude("**/jooq/**", "**/jooqGen/**")
}

// Tests legitimately wire many collaborators and event payloads; production code keeps the strict
// limits. The integration test widens them further because it also drives Flyway and JDBC.
tasks.named<Checkstyle>("checkstyleTest") {
    configProperties =
        mapOf(
            "max.parameters" to "6",
            "max.class.fan.out" to "24",
        )
}

tasks.named<Checkstyle>("checkstyleIntegrationTest") {
    configProperties =
        mapOf(
            "max.parameters" to "8",
            "max.class.fan.out" to "30",
        )
}

spotless {
    java {
        targetExclude("src/jooq/**", "src/jooqGen/**")
    }
}

spotbugs {
    excludeFilter.set(file("config/spotbugs-exclude.xml"))
}

tasks.withType<JavaCompile>().configureEach {
    options.errorprone.excludedPaths = ".*(build/generated|src/jooq|src/jooqGen).*"
}


// MPC-418: enforce the minimum line coverage on the AUL domain model only.
val domainCoverageVerification =
    tasks.register<JacocoCoverageVerification>("jacocoDomainCoverageVerification") {
        group = "verification"
        description = "Verifies at least 80% line coverage for the AUL domain package."
        dependsOn(tasks.named("test"))
        executionData(tasks.named("test").get())
        classDirectories.setFrom(
            sourceSets.main.get().output.classesDirs.asFileTree.matching {
                include("ec/edu/mentora/classroom/domain/**")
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

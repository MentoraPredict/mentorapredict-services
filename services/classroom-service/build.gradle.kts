import net.ltgt.gradle.errorprone.errorprone
import org.springframework.boot.gradle.plugin.SpringBootPlugin

plugins {
    id("mentora.servicio")
}

val libs = the<VersionCatalogsExtension>().named("libs")

// Generated jOOQ sources are committed under src/jooq/java so the normal build needs no database.
sourceSets {
    main {
        java.srcDir("src/jooq/java")
    }
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-jooq")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-kafka")
    implementation(project(":libs:platform"))
    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    testImplementation(project(":libs:arch-rules"))
    testImplementation(project(":libs:testing"))
    testImplementation("org.awaitility:awaitility")
}

// Code generation is not part of the build: it needs Docker and only runs when the schema
// changes. `./gradlew :services:classroom-service:generateJooq` rewrites src/jooq/java.
val jooqGen: SourceSet = sourceSets.create("jooqGen")

configurations["jooqGenImplementation"].extendsFrom(configurations["testImplementation"])

dependencies {
    "jooqGenImplementation"(platform(SpringBootPlugin.BOM_COORDINATES))
    "jooqGenImplementation"(platform(libs.findLibrary("testcontainers-bom").get()))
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

// The integration test drives Flyway, Spring, Testcontainers and JDBC at once. Its fan-out and
// helper signatures are wider than production code, so this source set gets its own limits.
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

// The Lambda authorizer of the API Gateway. It lives under services/ so the pipeline checks it like
// the services, but it is not a Spring Boot application: it takes the shared Java and quality
// settings and packages a ZIP that Lambda can run.

import org.springframework.boot.gradle.plugin.SpringBootPlugin

plugins {
    id("mentora.biblioteca")
}

dependencies {
    // Only the BOM of Spring Boot, for the versions. The function does not use Spring.
    implementation(platform(SpringBootPlugin.BOM_COORDINATES))
    implementation(platform(libs.aws.sdk.bom))

    implementation(libs.nimbus.jose.jwt)
    implementation("io.lettuce:lettuce-core")
    // One call at start-up: the small HTTP client of the JDK is enough.
    implementation("software.amazon.awssdk:secretsmanager") {
        exclude(group = "software.amazon.awssdk", module = "apache-client")
        exclude(group = "software.amazon.awssdk", module = "netty-nio-client")
    }
    implementation("software.amazon.awssdk:url-connection-client")

    testImplementation(project(":libs:arch-rules"))
}

// Integration tests live in src/integrationTest, as in the services. They need Docker.
val integrationTest: SourceSet =
    sourceSets.create("integrationTest") {
        compileClasspath += sourceSets["main"].output
        runtimeClasspath += sourceSets["main"].output
    }

configurations["integrationTestImplementation"].extendsFrom(
    configurations["implementation"], configurations["testImplementation"])
configurations["integrationTestRuntimeOnly"].extendsFrom(
    configurations["runtimeOnly"], configurations["testRuntimeOnly"])

dependencies {
    "integrationTestImplementation"("org.testcontainers:testcontainers-junit-jupiter")
}

tasks.register<Test>("integrationTest") {
    description = "Runs the integration tests against real containers (needs Docker)."
    group = "verification"
    testClassesDirs = integrationTest.output.classesDirs
    classpath = integrationTest.runtimeClasspath
    shouldRunAfter(tasks.named("test"))
}

// The package that Terraform uploads: classes at the root and libraries under lib/.
val lambdaZip =
    tasks.register<Zip>("lambdaZip") {
        description = "Builds the deployment package of the Lambda function."
        group = "build"
        from(sourceSets["main"].output)
        into("lib") { from(configurations.runtimeClasspath) }
        archiveFileName = "api-authorizer.zip"
        destinationDirectory = layout.buildDirectory.dir("lambda")
        isPreserveFileTimestamps = false
        isReproducibleFileOrder = true
    }

tasks.named("assemble") { dependsOn(lambdaZip) }

// Tests name more types than a production class. Production code keeps the default limit.
listOf("checkstyleTest", "checkstyleIntegrationTest").forEach { name ->
    tasks.named<Checkstyle>(name) {
        configProperties = mapOf("max.parameters" to "4", "max.class.fan.out" to "15")
    }
}

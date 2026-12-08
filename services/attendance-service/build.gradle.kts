plugins {
    id("mentora.servicio")
    id("mentora.openapi")
}

dependencies {
    compileOnly(libs.spotbugs.annotations)
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-jooq")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
    implementation(platform(libs.aws.sdk.bom))
    implementation("software.amazon.awssdk:s3")
    implementation(project(":libs:platform"))
    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")
    testImplementation(project(":libs:arch-rules"))
    testImplementation(project(":libs:testing"))
}

// Contract first: see mentora.openapi.
openApiGenerate {
    apiPackage = "ec.edu.mentora.attendance.interfaces.rest"
    modelPackage = "ec.edu.mentora.attendance.interfaces.rest.model"
}

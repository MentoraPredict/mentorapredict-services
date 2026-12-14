plugins {
    id("mentora.servicio")
}

dependencies {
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

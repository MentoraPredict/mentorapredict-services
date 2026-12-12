plugins {
    id("mentora.servicio")
}

dependencies {
    // Release train of Spring Cloud for the Spring Boot version of the repository.
    implementation(platform(libs.spring.cloud.dependencies))
    implementation("org.springframework.cloud:spring-cloud-starter-netflix-eureka-server")
    // Health checks for the platform (liveness and readiness).
    implementation("org.springframework.boot:spring-boot-starter-actuator")

    testImplementation(project(":libs:arch-rules"))
}

plugins {
    id("mentora.servicio")
}

dependencies {
    // Release train of Spring Cloud for the Spring Boot version of the repository.
    implementation(platform(libs.spring.cloud.dependencies))
    implementation("org.springframework.cloud:spring-cloud-starter-netflix-eureka-server")
    // Health checks for the platform (liveness and readiness).
    implementation("org.springframework.boot:spring-boot-starter-actuator")

    // Security: raises the Guava that the Eureka server brings (CVE-2026-102554). Remove it, with
    // its entry of the catalog, when the release train brings 33.7.2 or later.
    constraints {
        implementation(libs.guava)
    }

    testImplementation(project(":libs:arch-rules"))
}

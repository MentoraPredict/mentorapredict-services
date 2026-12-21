import org.springframework.boot.gradle.plugin.SpringBootPlugin

plugins {
    // Every service gets this library from the mentora.servicio convention.
    id("mentora.biblioteca")
}

dependencies {
    // Versions: Spring Boot, and the release train of Spring Cloud for the Eureka client.
    api(platform(SpringBootPlugin.BOM_COORDINATES))
    api(platform(libs.spring.cloud.dependencies))
    // Services resolve other services through DiscoveryClient and ServiceInstance.
    api("org.springframework.cloud:spring-cloud-commons")
    // The client without the starter: a service registers, it does not balance calls.
    implementation("org.springframework.cloud:spring-cloud-netflix-eureka-client")
    // Optional for the client module, but it does not start without them.
    implementation("org.springframework.cloud:spring-cloud-context")
    implementation("com.netflix.eureka:eureka-client")
    implementation("org.springframework.boot:spring-boot")
    compileOnly(libs.jspecify)
    constraints {
        implementation(libs.httpclient4)
    }

    testImplementation("org.springframework.boot:spring-boot")
}

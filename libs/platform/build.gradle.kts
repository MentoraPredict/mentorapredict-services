plugins {
    id("mentora.biblioteca")
}

dependencies {
    implementation(platform(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES))
    implementation("org.springframework:spring-jdbc")
    testImplementation("org.mockito:mockito-core")
}

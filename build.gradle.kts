// Analysis with the SonarQube of the course from a computer (docs/sonarqube.md). The Gradle plugin
// does not read sonar-project.properties, so what it needs is here; CI uses the properties file.
// The key and the token of each member are passed with -D and are never written here.
plugins {
    id("org.sonarqube") version "7.6.0.18749"
}

sonar {
    properties {
        property("sonar.projectVersion", "1.0")

        // The plugin finds the Java code of services and libs. This adds the rest of the repository.
        property("sonar.sources", ".github,build-logic,config,extensions,gitops,gradle,infra,ml,tests")
        property(
            "sonar.exclusions",
            "**/node_modules/**,**/dist/**,**/build/**,**/vendor/**,**/target/**,**/.terraform/**," +
                "**/tests/test_*.py,infra/local/modulo-b/Mpc576CryptoPoc.java",
        )
        property(
            "sonar.coverage.exclusions",
            "**/infrastructure/**,**/interfaces/**,**/*Application.java,infra/**,.github/**,ml/**,tests/**,verification/**",
        )
    }
}

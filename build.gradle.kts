// The SonarQube analysis from a computer is loaded only when its task is asked for. No other build,
// in CI or in a computer, has to download the plugin from Maven Central (CI analyses with the
// scanner CLI). The configuration is in gradle/sonar.gradle.
if (gradle.startParameter.taskNames.any { it.substringAfterLast(':') in setOf("sonar", "sonarqube") }) {
    apply(from = "gradle/sonar.gradle")
}

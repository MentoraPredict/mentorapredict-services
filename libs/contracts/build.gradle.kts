plugins {
    id("mentora.biblioteca")
}

val pythonExecutable = providers.gradleProperty("pythonExecutable").orElse("python3")

val lintModuleCTopics by tasks.registering(Exec::class) {
    group = "verification"
    description = "Validates Module C Kafka topic names and ownership metadata."
    workingDir = rootProject.projectDir
    commandLine(pythonExecutable.get(), ".github/scripts/lint_module_c_topics.py")
}

val testModuleCTopicLinter by tasks.registering(Exec::class) {
    group = "verification"
    description = "Tests the Module C topic naming validator."
    workingDir = rootProject.projectDir
    commandLine(
        pythonExecutable.get(),
        "-m",
        "unittest",
        "discover",
        "-s",
        ".github/scripts/tests",
        "-p",
        "test_module_c_topic_linter.py",
    )
}

tasks.named("check") {
    dependsOn(lintModuleCTopics, testModuleCTopicLinter)
}

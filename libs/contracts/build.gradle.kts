plugins {
    id("mentora.biblioteca")
    id("mentora.protobuf")
}

val libs = the<VersionCatalogsExtension>().named("libs")
val protobufVersion = libs.findVersion("protobuf").get().requiredVersion
val grpcVersion = libs.findVersion("grpc").get().requiredVersion

// The versioned Protobuf contracts are the single source for the internal gRPC API. Both the
// producer (ATT) and the consumer (AUL) compile the generated classes from this module, so the
// wire contract cannot drift between services. ACA remains a candidate pending consumer review;
// generating its messages and stubs does not publish or implement an ACA endpoint.
sourceSets.main {
    proto.srcDir("proto/attendance-service")
    proto.srcDir("proto/academic-service")
}

// Protobuf generates Serializable message classes with non-serializable collection fields; javac
// reports one [serial] warning per repeated field and the shared convention turns warnings into
// errors. Generated sources are excluded from the linters, so the warning is disabled here only.
tasks.withType<JavaCompile>().configureEach { options.compilerArgs.add("-Xlint:-serial") }

protobuf {
    protoc { artifact = "com.google.protobuf:protoc:$protobufVersion" }
    plugins { create("grpc") { artifact = "io.grpc:protoc-gen-grpc-java:$grpcVersion" } }
    generateProtoTasks {
        all().forEach { task -> task.plugins { create("grpc") } }
    }
}

dependencies {
    api(libs.findLibrary("protobuf-java").get())
    api(libs.findLibrary("grpc-protobuf").get())
    api(libs.findLibrary("grpc-stub").get())
    compileOnly(libs.findLibrary("javax-annotation-api").get())
}

// This module contains only generated Protobuf/gRPC sources and contract resources: it has no
// hand-written Java. The generator adds its output as its own source root, so path-based excludes
// cannot reach it, and both linters would report hundreds of findings in code nobody wrote. They
// are disabled for this project only; the contract is validated by buf and protoc, and every
// service that uses it keeps the full quality gate.
tasks.withType<Checkstyle>().configureEach { enabled = false }
tasks.withType<com.github.spotbugs.snom.SpotBugsTask>().configureEach { enabled = false }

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

val lintModuleCContracts by tasks.registering(Exec::class) {
    group = "verification"
    description = "Validates Module C Avro payloads, CloudEvents metadata and topic ACLs."
    workingDir = rootProject.projectDir
    commandLine(pythonExecutable.get(), ".github/scripts/lint_module_c_contracts.py")
}

val testModuleCContractsLinter by tasks.registering(Exec::class) {
    group = "verification"
    description = "Tests the Module C contract and envelope validator."
    workingDir = rootProject.projectDir
    commandLine(
        pythonExecutable.get(),
        "-m",
        "unittest",
        "discover",
        "-s",
        ".github/scripts/tests",
        "-p",
        "test_module_c_contracts.py",
    )
}

tasks.named("check") {
    dependsOn(
        lintModuleCTopics,
        testModuleCTopicLinter,
        lintModuleCContracts,
        testModuleCContractsLinter,
    )
}

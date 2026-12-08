// Contract first: generates the server interfaces and DTOs of a service from its own contract,
// libs/contracts/openapi/<service>.yaml. A service only names its packages:
//
//   openApiGenerate {
//       apiPackage = "ec.edu.mentora.<code>.interfaces.rest.api"
//       modelPackage = "ec.edu.mentora.<code>.interfaces.rest.model"
//   }
//
// and overrides a generator option, when it needs to, with configOptions.put("<name>", "<value>").

plugins {
    id("mentora.servicio")
    id("org.openapi.generator")
}

val generatedOpenApi = layout.buildDirectory.dir("generated/openapi")
val contract = rootProject.file("libs/contracts/openapi/${project.name}.yaml")

openApiGenerate {
    generatorName = "spring"
    // Passed as a file URI: with a plain path, resolving the $ref of an OpenAPI 3.1 contract fails
    // when a folder name has spaces.
    remoteInputSpec = contract.toURI().toString()
    outputDir = generatedOpenApi
    cleanupOutput = true
    // Only interfaces and models, no supporting files.
    globalProperties = mapOf("apis" to "", "models" to "")
    configOptions =
        mapOf(
            "interfaceOnly" to "true",
            "skipDefaultInterface" to "true",
            "useResponseEntity" to "false",
            "useSpringBoot4" to "true",
            "useJackson3" to "true",
            // Nullability with JSpecify, as in our code; Spring's own annotation is deprecated.
            "useJspecify" to "true",
            "useBeanValidation" to "true",
            "useTags" to "true",
            "openApiNullable" to "false",
            "documentationProvider" to "none",
            "annotationLibrary" to "none",
            "hideGenerationTimestamp" to "true",
        )
}

sourceSets.main {
    java.srcDir(generatedOpenApi.map { it.dir("src/main/java") })
}

// With a URI the plugin does not watch the file, so it is declared here: editing the contract
// generates the code again.
tasks.named("openApiGenerate") { inputs.file(contract) }

tasks.named("compileJava") { dependsOn(tasks.named("openApiGenerate")) }

// The quality tools check our code, not the generated one.
tasks.withType<Checkstyle>().configureEach {
    exclude { it.file.invariantSeparatorsPath.contains("/build/generated/") }
}

spotbugs {
    excludeFilter = rootProject.file("config/spotbugs/generated-exclude.xml")
}

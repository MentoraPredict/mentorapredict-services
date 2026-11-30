# Shared image for the ten Module C services. The service is selected with the SERVICE build arg:
#
#   docker build -f infra/local/modulo-c/Dockerfile --build-arg SERVICE=classroom-service .
#
# All service images share the build-all stage, so Gradle compiles the ten jars once and the
# BuildKit cache serves the other nine builds. It targets the executable Spring Boot jar, not the
# -plain.jar.

FROM eclipse-temurin:21-jdk AS build-all

# The complete list is built in one Gradle run; the SERVICE arg only selects the jar to copy.
ARG SERVICES="classroom-service content-service assignment-service quiz-service grading-service attendance-service attendance-compliance-service analytics-service reporting-service risk-service"

WORKDIR /workspace
COPY . .
# The Gradle home is a BuildKit cache: dependencies survive source changes. It is not copied into
# the final image. --max-workers keeps the build inside the memory of a small development machine.
RUN --mount=type=cache,target=/root/.gradle,sharing=locked \
    chmod +x gradlew \
    && set --; for service in ${SERVICES}; do set -- "$@" ":services:${service}:bootJar"; done \
    && ./gradlew "$@" --no-daemon --max-workers=2 \
        -Pkotlin.compiler.execution.strategy=in-process \
    && mkdir -p /jars \
    && for service in ${SERVICES}; do \
        cp "/workspace/services/${service}/build/libs/${service}.jar" "/jars/${service}.jar"; \
    done

FROM eclipse-temurin:21-jre-alpine AS runtime
ARG SERVICE
WORKDIR /app
COPY --from=build-all "/jars/${SERVICE}.jar" /app/app.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

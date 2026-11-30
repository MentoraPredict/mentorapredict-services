# Shared image for the ten Module C services. The service is selected with the SERVICE build arg:
#
#   docker build -f infra/local/modulo-c/Dockerfile --build-arg SERVICE=classroom-service .
#
# It follows the multi-stage pattern of services/identity-service/Dockerfile and targets the
# executable Spring Boot jar, not the -plain.jar.

FROM eclipse-temurin:21-jdk AS jdk

# Keeps only the files that define the build, so editing sources does not change the next stage.
FROM jdk AS build-files
WORKDIR /workspace
COPY . .
RUN mkdir /build-files \
    && cp -r --parents gradlew gradle build-logic /build-files/ \
    && find . \( -name build.gradle.kts -o -name settings.gradle.kts -o -name gradle.properties \) \
        -exec cp --parents {} /build-files/ \;

FROM jdk AS build
ARG SERVICE
WORKDIR /workspace
# Cached layer: Gradle, build-logic and dependencies. It is rebuilt only when the files above change.
COPY --from=build-files /build-files/ ./
# The Gradle home and the compiled build-logic are BuildKit caches shared by the ten services, so
# the distribution, the dependencies and the convention plugins are prepared once. The caches are
# not copied into the final image.
RUN --mount=type=cache,target=/root/.gradle,sharing=locked \
    --mount=type=cache,target=/workspace/build-logic/build,sharing=locked \
    chmod +x gradlew && ./gradlew ":services:${SERVICE}:downloadDependencies" --no-daemon
COPY . .
RUN --mount=type=cache,target=/root/.gradle,sharing=locked \
    --mount=type=cache,target=/workspace/build-logic/build,sharing=locked \
    chmod +x gradlew && ./gradlew ":services:${SERVICE}:bootJar" --no-daemon \
    && cp "/workspace/services/${SERVICE}/build/libs/${SERVICE}.jar" /workspace/app.jar

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /workspace/app.jar /app/app.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

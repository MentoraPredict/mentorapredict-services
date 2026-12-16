FROM eclipse-temurin:21-jdk@sha256:8ad118b146aa92da815b576441acd6b42b38236797ad0b6edc8c200b85bb0734 AS jdk

# Keeps only the files that define the build, so editing sources does not change the next stage.
FROM jdk AS build-files
WORKDIR /workspace
COPY . .
RUN mkdir /build-files \
    && cp -r --parents gradlew gradle build-logic /build-files/ \
    && find . \( -name build.gradle.kts -o -name settings.gradle.kts -o -name gradle.properties \) \
        -exec cp --parents {} /build-files/ \;

FROM jdk AS build
WORKDIR /workspace
# Cached layer: Gradle, build-logic and dependencies. It is rebuilt only when the files above change.
# The script retries the 429 of Maven Central and limits the parallel downloads.
COPY --from=build-files /build-files/ ./
RUN chmod +x gradlew && bash gradle/retry-gradle.sh :services:attendance-service:downloadDependencies --no-daemon --max-workers=2
COPY . .
RUN chmod +x gradlew && bash gradle/retry-gradle.sh :services:attendance-service:bootJar --no-daemon --max-workers=2

FROM eclipse-temurin:21-jre@sha256:d77e090ae1f6970c047b443c6f0a6c1358b0426d44432bb5a7753408cd43de0d
# Security update of Ubuntu that the base image does not carry yet (CVE-2026-136270), and curl for
# the health check. Remove the upgrade when the base image brings libc6 2.43-2ubuntu2.8 or later.
RUN apt-get update \
    && DEBIAN_FRONTEND=noninteractive apt-get install --yes --no-install-recommends --only-upgrade \
        libc6 libc-bin libc-gconv-modules-extra locales \
    && apt-get install --yes --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*
# Rockcraft includes Pebble, but this image starts Java directly and does not use it.
RUN rm -f /usr/bin/pebble
WORKDIR /app
COPY --from=build /workspace/services/attendance-service/build/libs/*.jar /app/attendance-service.jar
HEALTHCHECK --interval=30s --timeout=5s --start-period=120s --retries=3 CMD ["curl", "--fail", "--silent", "--show-error", "--max-time", "3", "http://127.0.0.1:8080/actuator/health/readiness"]
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/attendance-service.jar"]

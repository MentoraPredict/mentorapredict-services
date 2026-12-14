#!/bin/sh
# Runs Gradle and retries when Maven Central answers 429 (Too Many Requests). Several image builds
# ask for the same artifacts at the same time, and the answer is temporary: the next attempt finds
# the remains of the previous one. Usage: sh gradle/retry-gradle.sh :services:<name>:<task>
set -eu

# Fewer parallel downloads make the 429 less likely while a build is still warming the cache.
WORKERS=2
ATTEMPTS=5
SECONDS_BETWEEN_ATTEMPTS=20

attempt=1
while :; do
    if ./gradlew "$@" --no-daemon --max-workers="$WORKERS"; then
        exit 0
    fi
    if [ "$attempt" -ge "$ATTEMPTS" ]; then
        echo "Gradle failed $ATTEMPTS times; nothing is retried after that." >&2
        exit 1
    fi
    echo "Gradle failed (attempt $attempt of $ATTEMPTS); retrying in ${SECONDS_BETWEEN_ATTEMPTS}s." >&2
    sleep "$SECONDS_BETWEEN_ATTEMPTS"
    attempt=$((attempt + 1))
done

#!/usr/bin/env bash
# Runs Gradle and retries only when Maven Central answers 429 (Too Many Requests): several builds ask
# for the same artifacts at the same time, and the answer is temporary. Any other failure is returned
# at once, so a real problem is not repeated five times.
# Usage: bash gradle/retry-gradle.sh <task> [options]
set -uo pipefail

ATTEMPTS=${GRADLE_ATTEMPTS:-5}
SECONDS_BETWEEN_ATTEMPTS=${GRADLE_RETRY_SECONDS:-20}
log="$(mktemp)"
trap 'rm -f "$log"' EXIT

attempt=1
while :; do
    if ./gradlew "$@" 2>&1 | tee "$log"; then
        exit 0
    fi
    if ! grep -q -e '429' -e 'Too Many Requests' "$log"; then
        echo "Gradle failed for a reason that a retry does not solve." >&2
        exit 1
    fi
    if [ "$attempt" -ge "$ATTEMPTS" ]; then
        echo "Maven Central answered 429 on $ATTEMPTS attempts; nothing is retried after that." >&2
        exit 1
    fi
    echo "Maven Central answered 429 (attempt $attempt of $ATTEMPTS); retrying in ${SECONDS_BETWEEN_ATTEMPTS}s." >&2
    sleep "$SECONDS_BETWEEN_ATTEMPTS"
    attempt=$((attempt + 1))
done

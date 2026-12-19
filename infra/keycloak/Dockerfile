# Keycloak of a deployed environment, with the realm it starts with (ADR-0007). The local environment
# uses the public image in development mode instead: see compose.yml. Build context: this directory.
# 26.8.2-5, rebuilt on 14 December 2026 on a UBI9 base with the glibc of CVE-2026-136270 fixed.
ARG KEYCLOAK_IMAGE=quay.io/keycloak/keycloak:26.8.2@sha256:8671e6d0c04be1cbad611282a4f01180c548af08a2b028686b00245e90c24406

FROM ${KEYCLOAK_IMAGE} AS build
# Fixed when the image is built; everything else arrives when it starts.
ENV KC_DB=postgres \
    KC_HEALTH_ENABLED=true \
    KC_HTTP_RELATIVE_PATH=/auth
RUN /opt/keycloak/bin/kc.sh build

FROM ${KEYCLOAK_IMAGE}
COPY --from=build /opt/keycloak/ /opt/keycloak/
# Imported only when the realm does not exist yet. Its ${MENTORA_*} values come from the environment.
COPY realm/ /opt/keycloak/data/import/
# The user of the base image, said here so that it does not depend on it.
USER 1000
ENTRYPOINT ["/opt/keycloak/bin/kc.sh"]
CMD ["start", "--optimized", "--import-realm"]

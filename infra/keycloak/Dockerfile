# Keycloak of a deployed environment, with the realm it starts with (ADR-0007). The local environment
# uses the public image in development mode instead: see compose.yml. Build context: this directory.
ARG KEYCLOAK_IMAGE=quay.io/keycloak/keycloak:26.8.2@sha256:b12c63c23040beff917078db3d32acfefae21383dc96362cd4b47dd7a9e3ec43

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
ENTRYPOINT ["/opt/keycloak/bin/kc.sh"]
CMD ["start", "--optimized", "--import-realm"]

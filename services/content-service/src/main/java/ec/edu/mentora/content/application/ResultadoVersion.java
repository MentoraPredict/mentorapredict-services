package ec.edu.mentora.content.application;

import ec.edu.mentora.content.domain.VersionContenido;

/** Result of publishing a version: creada is false when an Idempotency-Key replayed it. */
public record ResultadoVersion(VersionContenido version, boolean creada) {}

package ec.edu.mentora.content.application;

import ec.edu.mentora.content.domain.Contenido;

/** Result of creating a content: created is false when an Idempotency-Key replayed it. */
public record ResultadoContenido(Contenido contenido, boolean creado) {}

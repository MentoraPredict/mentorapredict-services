package ec.edu.mentora.classroom.application.asistencia;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Approves or rejects a pending justification. */
public record DecidirJustificacionRemota(
    UUID id,
    boolean aprobar,
    @Nullable String motivoRechazo,
    String idempotencyKey,
    String autorizacion) {}

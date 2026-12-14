package ec.edu.mentora.classroom.application.asistencia;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Justification returned by attendance-service. */
@SuppressWarnings("checkstyle:ParameterNumber")
public record JustificacionRemota(
    UUID id,
    UUID asistenciaId,
    UUID estudianteId,
    UUID representanteId,
    String motivo,
    @Nullable String archivoEvidenciaId,
    String estado,
    Instant solicitadaEn,
    @Nullable UUID revisadaPor,
    @Nullable Instant revisadaEn,
    @Nullable String motivoRechazo) {}

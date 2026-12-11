package ec.edu.mentora.classroom.application.asistencia;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Records one student state through attendance-service. */
public record RegistrarAsistenciaRemota(
    UUID sesionId,
    UUID estudianteId,
    String estado,
    @Nullable Instant dispositivoRegistradoEn,
    @Nullable Integer dispositivoOffsetMinutos,
    @Nullable String idempotencyKey,
    String autorizacion) {}

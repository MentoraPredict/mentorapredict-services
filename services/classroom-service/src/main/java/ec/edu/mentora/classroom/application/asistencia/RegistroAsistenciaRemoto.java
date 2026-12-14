package ec.edu.mentora.classroom.application.asistencia;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Explicit attendance record returned by attendance-service. */
public record RegistroAsistenciaRemoto(
    UUID id,
    UUID sesionId,
    UUID estudianteId,
    String estado,
    Instant registradaEn,
    long version,
    @Nullable Instant dispositivoRegistradoEn,
    @Nullable Integer dispositivoOffsetMinutos) {}

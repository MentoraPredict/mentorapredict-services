package ec.edu.mentora.classroom.application.asistencia;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Corrects one attendance record using optimistic concurrency. */
public record CorregirAsistenciaRemota(
    UUID registroId,
    String estado,
    long versionEsperada,
    @Nullable Instant dispositivoRegistradoEn,
    @Nullable Integer dispositivoOffsetMinutos,
    String autorizacion) {}

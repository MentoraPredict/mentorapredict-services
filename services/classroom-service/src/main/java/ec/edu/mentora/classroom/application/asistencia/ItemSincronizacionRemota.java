package ec.edu.mentora.classroom.application.asistencia;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** One record of an offline roll call batch. */
public record ItemSincronizacionRemota(
    UUID clientRecordId,
    UUID estudianteId,
    String estado,
    @Nullable Instant dispositivoRegistradoEn,
    @Nullable Integer dispositivoOffsetMinutos) {}

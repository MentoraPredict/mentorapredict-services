package ec.edu.mentora.classroom.application.asistencia;

import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Filters of the attendance summary list. */
public record ConsultarResumenesRemota(
    @Nullable UUID estudianteId,
    @Nullable UUID aulaId,
    LocalDate desde,
    LocalDate hasta,
    int pageSize,
    @Nullable String pageToken,
    String autorizacion) {}

package ec.edu.mentora.classroom.application.asistencia;

import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Scope of a single attendance summary. */
public record ConsultarResumenRemota(
    UUID estudianteId,
    @Nullable UUID aulaId,
    LocalDate desde,
    LocalDate hasta,
    String autorizacion) {}

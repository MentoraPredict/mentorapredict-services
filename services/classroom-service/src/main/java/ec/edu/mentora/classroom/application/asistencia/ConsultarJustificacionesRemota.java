package ec.edu.mentora.classroom.application.asistencia;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Filters of the justification list. */
public record ConsultarJustificacionesRemota(
    @Nullable String estado,
    @Nullable UUID estudianteId,
    int pageSize,
    @Nullable String pageToken,
    String autorizacion) {}

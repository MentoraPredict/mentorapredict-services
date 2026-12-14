package ec.edu.mentora.attendance.application;

import ec.edu.mentora.attendance.domain.Justification.Status;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Filter of one justification list page. */
public record ConsultaJustificacionesComando(
    @Nullable Status estado,
    @Nullable UUID estudianteId,
    int pageSize,
    @Nullable String pageToken) {}

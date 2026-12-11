package ec.edu.mentora.attendance.application;

import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Filter of one attendance summary page. */
@SuppressWarnings("checkstyle:ParameterNumber")
public record ListaResumenComando(
    @Nullable UUID estudianteId,
    @Nullable UUID aulaId,
    LocalDate desde,
    LocalDate hasta,
    int pageSize,
    @Nullable String pageToken) {}

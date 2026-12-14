package ec.edu.mentora.attendance.application;

import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** One attendance summary of a student in a date range. */
@SuppressWarnings("checkstyle:ParameterNumber")
public record ResumenAsistencia(
    UUID estudianteId,
    @Nullable UUID aulaId,
    LocalDate desde,
    LocalDate hasta,
    int totalRegistros,
    int presentes,
    int atrasos,
    int faltasJustificadas,
    int faltasInjustificadas,
    int permisos,
    int porcentajeAsistencia,
    int faltasConsecutivas,
    boolean preaviso,
    boolean critico,
    boolean alertaAusentismo) {}

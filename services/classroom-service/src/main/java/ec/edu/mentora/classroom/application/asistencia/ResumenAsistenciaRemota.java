package ec.edu.mentora.classroom.application.asistencia;

import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Attendance summary of one student in a date range. */
@SuppressWarnings("checkstyle:ParameterNumber")
public record ResumenAsistenciaRemota(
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

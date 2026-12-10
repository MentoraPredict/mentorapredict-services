package ec.edu.mentora.classroom.application.asistencia;

import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Paginated read of a session, a student or a classroom. */
public record ConsultarAsistenciaRemota(
    TipoConsulta tipo,
    UUID entidadId,
    @Nullable LocalDate desde,
    @Nullable LocalDate hasta,
    @Nullable String estado,
    int pageSize,
    @Nullable String pageToken,
    String autorizacion) {

  public enum TipoConsulta {
    SESION,
    ESTUDIANTE,
    AULA
  }
}

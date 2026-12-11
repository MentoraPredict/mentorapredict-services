package ec.edu.mentora.attendance.application.port.out;

import ec.edu.mentora.attendance.application.ConsultaJustificaciones;
import ec.edu.mentora.attendance.application.JustificacionListada;
import ec.edu.mentora.attendance.domain.EstadoAsistencia;
import ec.edu.mentora.attendance.domain.Justification;
import ec.edu.mentora.attendance.domain.JustificationDecision;
import ec.edu.mentora.attendance.domain.RegistroAsistencia;
import ec.edu.mentora.attendance.domain.SesionAsistencia;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

@SuppressWarnings("checkstyle:ClassFanOutComplexity")
public interface AsistenciaRepositoryPort {

  /** Opens the session or returns the existing one for the same classroom and date. */
  SesionAsistencia abrirSesion(SesionAsistencia sesion);

  Optional<SesionAsistencia> buscarSesionPorAulaYFecha(UUID aulaId, LocalDate fecha);

  SesionAsistencia obtenerSesion(UUID sesionId);

  void bloquearSesionAbierta(UUID sesionId);

  /** Inserts the record; a retry with the same student and state returns the stored row. */
  RegistroAsistencia registrar(RegistroAsistencia registro);

  Optional<RegistroAsistencia> buscarRegistroDeEstudiante(UUID sesionId, UUID estudianteId);

  Optional<RegistroAsistencia> buscarRegistroPorId(UUID registroId);

  /** Inserts the record using the client id; a repeated id does not duplicate the row. */
  RegistroAsistencia registrarSincronizado(RegistroAsistencia registro);

  RegistroAsistencia obtenerRegistro(UUID registroId);

  /** Applies a correction when the stored version matches; otherwise fails with a conflict. */
  RegistroAsistencia corregir(CorreccionAsistencia correccion);

  boolean markAsJustified(UUID registroId);

  Justification createJustification(Justification justification);

  Justification findJustificationById(UUID justificationId);

  /** The justification already stored for an Idempotency-Key, if any. */
  Optional<Justification> findJustificationByIdempotencyKey(String clave);

  /** Visible justifications, filtered by the relationship the actor holds. */
  List<JustificacionListada> listarJustificaciones(ConsultaJustificaciones consulta);

  boolean decideJustificationIfRequested(UUID justificationId, JustificationDecision decision);

  boolean cerrarSesion(UUID sesionId, Instant instanteServidor);

  List<RegistroAsistencia> listarPorSesion(UUID sesionId);

  List<RegistroAsistencia> listarPorSesion(
      UUID sesionId,
      @Nullable EstadoAsistencia estado,
      int limite,
      @Nullable CursorAsistencia cursor);

  List<RegistroAsistencia> listarPorEstudiante(ConsultaAsistencia consulta);

  List<RegistroAsistencia> listarPorAula(ConsultaAsistencia consulta);

  /** Registers an Idempotency-Key; returns false when the key had already been processed. */
  boolean registrarIdempotencia(
      String clave, String operacion, UUID sesionId, @Nullable UUID registroId);

  Optional<UUID> buscarIdempotencia(String clave, String operacion);

  /** Keyset cursor of the paginated reads: registration instant and record identifier. */
  record CursorAsistencia(Instant registradaEn, UUID id) {}

  /** A correction with optimistic concurrency and optional device metadata. */
  record CorreccionAsistencia(
      UUID registroId,
      EstadoAsistencia nuevoEstado,
      long versionEsperada,
      Instant corregidaEn,
      @Nullable Instant dispositivoRegistradoEn,
      @Nullable Integer dispositivoOffsetMinutos) {
    public CorreccionAsistencia {
      if (registroId == null || nuevoEstado == null || corregidaEn == null) {
        throw new IllegalArgumentException("A correction requires its record, state and instant");
      }
      if (versionEsperada < 0) {
        throw new IllegalArgumentException("The expected version cannot be negative");
      }
    }
  }

  /** Filter and page of a read scoped by student or by classroom. */
  record ConsultaAsistencia(
      UUID entidadId,
      LocalDate desde,
      LocalDate hasta,
      int limite,
      @Nullable CursorAsistencia cursor) {
    public ConsultaAsistencia {
      if (entidadId == null || desde == null || hasta == null) {
        throw new IllegalArgumentException("A paginated read requires its scope and date range");
      }
      if (desde.isAfter(hasta)) {
        throw new IllegalArgumentException("The date range is inverted");
      }
      if (limite < 1) {
        throw new IllegalArgumentException("The page size must be positive");
      }
    }
  }
}

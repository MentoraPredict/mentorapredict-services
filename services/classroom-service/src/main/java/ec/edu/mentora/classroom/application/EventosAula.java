package ec.edu.mentora.classroom.application;

import ec.edu.mentora.classroom.application.port.out.OutboxEvent;
import ec.edu.mentora.classroom.domain.Aula;
import ec.edu.mentora.platform.correlation.CorrelationContext;
import ec.edu.mentora.platform.id.IdGenerator;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Builds the outbox events of the classroom aggregate.
 *
 * <p>Every event shares the same envelope fields. The data object carries identifiers and
 * timestamps only, so no personal data of minors reaches the topic.
 */
@Component
public class EventosAula {

  static final String AGREGADO = "Aula";
  static final String TIPO_CREADA = "AulaCreada";
  static final String TIPO_CERRADA = "AulaCerrada";
  static final String TIPO_MATRICULADO = "EstudianteMatriculado";
  static final String TIPO_RETIRADO = "EstudianteRetirado";

  private final IdGenerator ids;

  public EventosAula(IdGenerator ids) {
    this.ids = ids;
  }

  public OutboxEvent aulaCreada(UUID tenantId, Aula aula) {
    return evento(
        tenantId,
        aula.id(),
        TIPO_CREADA,
        aula.creadaEn(),
        Map.of(
            "aulaId", aula.id(),
            "anioLectivo", aula.anioLectivo(),
            "paraleloId", aula.paraleloId(),
            "asignaturaId", aula.asignaturaId(),
            "docenteId", aula.docenteId()));
  }

  public OutboxEvent aulaCerrada(UUID tenantId, Aula aula) {
    return aulaCerrada(tenantId, aula.id(), aula.actualizadaEn());
  }

  public OutboxEvent aulaCerrada(UUID tenantId, UUID aulaId, Instant momento) {
    return evento(
        tenantId,
        aulaId,
        TIPO_CERRADA,
        momento,
        Map.of("aulaId", aulaId, "cerradaEn", momento.toString()));
  }

  public OutboxEvent estudianteMatriculado(
      UUID tenantId, UUID aulaId, UUID estudianteId, Instant momento) {
    return evento(
        tenantId,
        aulaId,
        TIPO_MATRICULADO,
        momento,
        Map.of(
            "aulaId", aulaId, "estudianteId", estudianteId, "matriculadoEn", momento.toString()));
  }

  public OutboxEvent estudianteRetirado(
      UUID tenantId, UUID aulaId, UUID estudianteId, Instant momento) {
    return evento(
        tenantId,
        aulaId,
        TIPO_RETIRADO,
        momento,
        Map.of("aulaId", aulaId, "estudianteId", estudianteId, "retiradoEn", momento.toString()));
  }

  @SuppressWarnings("checkstyle:ParameterNumber")
  private OutboxEvent evento(
      UUID tenantId, UUID agregadoId, String tipo, Instant momento, Map<String, Object> datos) {
    return new OutboxEvent(
        tenantId,
        ids.newId(),
        AGREGADO,
        agregadoId,
        tipo,
        TopicosAul.AULA,
        correlacion(),
        momento,
        datos);
  }

  private static String correlacion() {
    return CorrelationContext.current().orElseGet(() -> UUID.randomUUID().toString());
  }
}

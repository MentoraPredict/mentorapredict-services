package ec.edu.mentora.assignment.application;

import ec.edu.mentora.assignment.application.port.out.OutboxEvent;
import ec.edu.mentora.assignment.domain.Tarea;
import ec.edu.mentora.platform.correlation.CorrelationContext;
import ec.edu.mentora.platform.id.IdGenerator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Builds the ASG outbox events of {@code mp.asg.tarea.v1}.
 *
 * <p>The payload carries references and dates only: never the full statement, the rubric text or
 * personal data. The partition key is the classroom identifier, never the tenant.
 */
@Component
public class EventosTarea {

  static final String AGREGADO_TAREA = "Tarea";
  static final String TIPO_PUBLICADA = "TareaPublicada";

  private final IdGenerator ids;

  public EventosTarea(IdGenerator ids) {
    this.ids = ids;
  }

  /** Builds {@code TareaPublicada} for an already published assignment. */
  public OutboxEvent tareaPublicada(UUID tenantId, Tarea tarea) {
    if (tarea.publicadaEn() == null) {
      throw new IllegalArgumentException("Solo una tarea publicada genera TareaPublicada");
    }
    Map<String, Object> datos = new LinkedHashMap<>();
    datos.put("tareaId", tarea.id());
    datos.put("aulaId", tarea.aulaId());
    datos.put("unidadId", tarea.unidadId());
    datos.put("puntajeMaximo", tarea.puntajeMaximo().toPlainString());
    datos.put("venceEn", tarea.venceEn().toEpochMilli());
    datos.put("publicadaEn", tarea.publicadaEn().toEpochMilli());
    datos.put("permiteEntregaTardia", tarea.permiteEntregaTardia());
    return new OutboxEvent(
        tenantId,
        ids.newId(),
        AGREGADO_TAREA,
        tarea.id(),
        tarea.aulaId(),
        TIPO_PUBLICADA,
        TopicosAsg.TAREA,
        correlacion(),
        tarea.publicadaEn(),
        datos);
  }

  private static String correlacion() {
    return CorrelationContext.current().orElseGet(() -> UUID.randomUUID().toString());
  }
}

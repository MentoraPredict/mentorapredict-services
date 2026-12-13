package ec.edu.mentora.classroom.application;

import ec.edu.mentora.classroom.application.port.out.OutboxEvent;
import ec.edu.mentora.classroom.domain.ActividadHora;
import ec.edu.mentora.classroom.domain.Anuncio;
import ec.edu.mentora.classroom.domain.ContadoresActividad;
import ec.edu.mentora.classroom.domain.Unidad;
import ec.edu.mentora.platform.correlation.CorrelationContext;
import ec.edu.mentora.platform.id.IdGenerator;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Builds the outbox events of units, announcements and activity.
 *
 * <p>The payload never carries the announcement text, a device, an IP address or a student
 * identifier. An announcement event is a summary so the messaging service can decide whom to
 * notify; an activity event is the counter of one classroom in one hour.
 */
@Component
public class EventosContenido {

  static final String AGREGADO_UNIDAD = "Unidad";
  static final String AGREGADO_ANUNCIO = "Anuncio";
  static final String AGREGADO_ACTIVIDAD = "Actividad";
  static final String TIPO_UNIDAD = "UnidadPublicada";
  static final String TIPO_ANUNCIO = "AnuncioPublicado";
  static final String TIPO_ACTIVIDAD = "ActividadRegistrada";

  private final IdGenerator ids;

  public EventosContenido(IdGenerator ids) {
    this.ids = ids;
  }

  public OutboxEvent unidadPublicada(UUID tenantId, Unidad unidad) {
    Map<String, Object> datos = new LinkedHashMap<>();
    datos.put("unidadId", unidad.id());
    datos.put("aulaId", unidad.aulaId());
    datos.put("titulo", unidad.titulo());
    datos.put("orden", unidad.orden());
    datos.put("publicadaEn", unidad.creadaEn().toString());
    return evento(
        tenantId,
        AGREGADO_UNIDAD,
        unidad.id(),
        TIPO_UNIDAD,
        TopicosAul.UNIDAD,
        unidad.creadaEn(),
        datos);
  }

  public OutboxEvent anuncioPublicado(UUID tenantId, Anuncio anuncio) {
    Map<String, Object> datos = new LinkedHashMap<>();
    datos.put("anuncioId", anuncio.id());
    datos.put("aulaId", anuncio.aulaId());
    datos.put("autorId", anuncio.autorId());
    datos.put("titulo", anuncio.titulo());
    datos.put("fijado", anuncio.fijado());
    datos.put("publicadoEn", anuncio.publicadoEn().toString());
    return evento(
        tenantId,
        AGREGADO_ANUNCIO,
        anuncio.id(),
        TIPO_ANUNCIO,
        TopicosAul.ANUNCIO,
        anuncio.publicadoEn(),
        datos);
  }

  public OutboxEvent actividadRegistrada(UUID tenantId, ActividadHora actividad) {
    ContadoresActividad contadores = actividad.contadores();
    Map<String, Object> datos = new LinkedHashMap<>();
    datos.put("aulaId", actividad.aulaId());
    datos.put("hora", actividad.hora().toString());
    datos.put("accesos", contadores.accesos());
    datos.put("entregasATiempo", contadores.entregasATiempo());
    datos.put("entregasTardias", contadores.entregasTardias());
    datos.put("participaciones", contadores.participaciones());
    datos.put("minutosActividad", contadores.minutosActividad());
    return evento(
        tenantId,
        AGREGADO_ACTIVIDAD,
        actividad.aulaId(),
        TIPO_ACTIVIDAD,
        TopicosAul.ACTIVIDAD,
        actividad.hora(),
        datos);
  }

  @SuppressWarnings("checkstyle:ParameterNumber")
  private OutboxEvent evento(
      UUID tenantId,
      String agregadoTipo,
      UUID agregadoId,
      String tipo,
      String topico,
      Instant momento,
      Map<String, Object> datos) {
    return new OutboxEvent(
        tenantId,
        ids.newId(),
        agregadoTipo,
        agregadoId,
        tipo,
        topico,
        correlacion(),
        momento,
        datos);
  }

  private static String correlacion() {
    return CorrelationContext.current().orElseGet(() -> UUID.randomUUID().toString());
  }
}

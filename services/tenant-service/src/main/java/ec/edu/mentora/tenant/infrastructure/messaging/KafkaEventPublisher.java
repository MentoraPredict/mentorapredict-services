package ec.edu.mentora.tenant.infrastructure.messaging;

import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import ec.edu.mentora.tenant.application.port.out.EventPublisherPort;
import ec.edu.mentora.tenant.domain.institution.InstitutionRegistered;
import ec.edu.mentora.tenant.domain.institution.ModuleSwitched;
import ec.edu.mentora.tenant.domain.institution.ParameterChanged;
import ec.edu.mentora.tenant.domain.institution.TenantEvent;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Publishes the events of the institution as CloudEvents 1.0 in JSON, as identity-service does,
 * until the shared envelope of MPC-98 exists: {@code EVT-TEN-ModuloActivado} and {@code
 * EVT-TEN-ModuloDesactivado} by the module topic, whose key is the institution and the module so it
 * can keep only the last state of each module, and {@code EVT-TEN-InstitucionCreada} and {@code
 * EVT-TEN-ParametroModificado} by the institution topic, keyed by the institution.
 */
final class KafkaEventPublisher implements EventPublisherPort {
  static final String TOPIC = "mp.a.modulo.v1";
  static final String INSTITUTION_TOPIC = "mp.a.institucion.v1";
  static final String ACTIVATED = "EVT-TEN-ModuloActivado";
  static final String DEACTIVATED = "EVT-TEN-ModuloDesactivado";
  static final String CREATED = "EVT-TEN-InstitucionCreada";
  static final String PARAMETER = "EVT-TEN-ParametroModificado";

  private final KafkaTemplate<String, String> kafka;
  private final JsonMapper json = JsonMapper.builder().build();

  KafkaEventPublisher(KafkaTemplate<String, String> kafka) {
    this.kafka = kafka;
  }

  @Override
  public void publish(UUID institutionId, TenantEvent event) {
    String topic = event instanceof ModuleSwitched ? TOPIC : INSTITUTION_TOPIC;
    try {
      kafka
          .send(topic, key(institutionId, event), payload(institutionId, event))
          .get(5, TimeUnit.SECONDS);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new ServiceUnavailableException("Event publication interrupted", interrupted);
    } catch (ExecutionException | TimeoutException | KafkaException failed) {
      // The template fails at once, without a future, when it cannot even ask the broker.
      throw new ServiceUnavailableException("Event could not be published", failed);
    }
  }

  private static String key(UUID institutionId, TenantEvent event) {
    if (event instanceof ModuleSwitched module) {
      return institutionId + ":" + module.code();
    }
    return institutionId.toString();
  }

  /** The envelope; the data are the fields of the Avro schemas of the event. */
  String payload(UUID institutionId, TenantEvent event) {
    Map<String, Object> envelope = new LinkedHashMap<>();
    envelope.put("specversion", "1.0");
    envelope.put("id", event.eventId().toString());
    envelope.put("type", type(event));
    envelope.put("source", "urn:mentora:tenant-service");
    envelope.put("tenantid", institutionId.toString());
    envelope.put("time", event.occurredAt().toString());
    if (event instanceof ParameterChanged parameter && parameter.actorId() != null) {
      envelope.put("actor", parameter.actorId().toString());
    }
    envelope.put("data", data(institutionId, event));
    return json.writeValueAsString(envelope);
  }

  private static String type(TenantEvent event) {
    return switch (event) {
      case ModuleSwitched module -> module.enabled() ? ACTIVATED : DEACTIVATED;
      case InstitutionRegistered registered -> CREATED;
      case ParameterChanged parameter -> PARAMETER;
    };
  }

  /** Dates are ISO 8601 text and the instant is UTC, as in the other JSON events. */
  private static Map<String, Object> data(UUID institutionId, TenantEvent event) {
    return switch (event) {
      case ModuleSwitched module -> moduleData(institutionId, module);
      case InstitutionRegistered registered -> registrationData(institutionId, registered);
      case ParameterChanged parameter -> parameterData(institutionId, parameter);
    };
  }

  /** The values are the JSON of the parameter, as text: each parameter has its own shape. */
  private static Map<String, Object> parameterData(UUID institutionId, ParameterChanged event) {
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("tenantId", institutionId.toString());
    data.put("parametro", event.code());
    data.put(
        "accion",
        event.change() == ParameterChanged.Change.VERSION_ADDED
            ? "VERSION_AGREGADA"
            : "VERSION_ARCHIVADA");
    data.put("vigenteDesde", event.validFrom().toString());
    if (event.previousValue() != null) {
      data.put("valorAnterior", event.previousValue());
    }
    if (event.newValue() != null) {
      data.put("valorNuevo", event.newValue());
    }
    return data;
  }

  /** There is no plan nor data location yet, so those optional fields are left out. */
  private static Map<String, Object> registrationData(
      UUID institutionId, InstitutionRegistered event) {
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("tenantId", institutionId.toString());
    data.put("amie", event.amie());
    data.put("nombre", event.name());
    data.put("modulosContratados", event.contractedModules());
    data.put("fechaInicio", event.startDate().toString());
    return data;
  }

  private static Map<String, Object> moduleData(UUID institutionId, ModuleSwitched event) {
    if (event.enabled()) {
      return Map.of(
          "tenantId",
          institutionId.toString(),
          "modulo",
          event.code(),
          "fechaInicio",
          event.occurredAt().atZone(ZoneOffset.UTC).toLocalDate().toString(),
          "parametros",
          Map.of());
    }
    // Turning a module off does not erase its data.
    return Map.of(
        "tenantId",
        institutionId.toString(),
        "modulo",
        event.code(),
        "instante",
        event.occurredAt().toString(),
        "politicaDatos",
        "CONSERVAR");
  }
}

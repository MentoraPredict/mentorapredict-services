package ec.edu.mentora.tenant.infrastructure.messaging;

import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import ec.edu.mentora.tenant.application.port.out.ModuleEventPublisherPort;
import ec.edu.mentora.tenant.domain.institution.ModuleSwitched;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Publishes {@code EVT-TEN-ModuloActivado} and {@code EVT-TEN-ModuloDesactivado} as CloudEvents 1.0
 * in JSON, as identity-service does, until the shared envelope of MPC-98 exists. The key is the
 * institution and the module, so the topic can keep only the last state of each module.
 */
final class KafkaModulePublisher implements ModuleEventPublisherPort {
  static final String TOPIC = "mp.a.modulo.v1";
  static final String ACTIVATED = "EVT-TEN-ModuloActivado";
  static final String DEACTIVATED = "EVT-TEN-ModuloDesactivado";

  private final KafkaTemplate<String, String> kafka;
  private final JsonMapper json = JsonMapper.builder().build();

  KafkaModulePublisher(KafkaTemplate<String, String> kafka) {
    this.kafka = kafka;
  }

  @Override
  public void publish(UUID institutionId, ModuleSwitched event) {
    String key = institutionId + ":" + event.code();
    try {
      kafka.send(TOPIC, key, payload(institutionId, event)).get(5, TimeUnit.SECONDS);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new ServiceUnavailableException("Module event publication interrupted", interrupted);
    } catch (ExecutionException | TimeoutException | KafkaException failed) {
      // The template fails at once, without a future, when it cannot even ask the broker.
      throw new ServiceUnavailableException("Module event could not be published", failed);
    }
  }

  /** The envelope; the data are the fields of the Avro schemas of the event. */
  String payload(UUID institutionId, ModuleSwitched event) {
    Map<String, Object> envelope =
        Map.of(
            "specversion",
            "1.0",
            "id",
            event.eventId().toString(),
            "type",
            event.enabled() ? ACTIVATED : DEACTIVATED,
            "source",
            "urn:mentora:tenant-service",
            "tenantid",
            institutionId.toString(),
            "time",
            event.occurredAt().toString(),
            "data",
            data(institutionId, event));
    return json.writeValueAsString(envelope);
  }

  /** Dates are ISO 8601 text and the instant is UTC, as in the other JSON events. */
  private static Map<String, Object> data(UUID institutionId, ModuleSwitched event) {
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

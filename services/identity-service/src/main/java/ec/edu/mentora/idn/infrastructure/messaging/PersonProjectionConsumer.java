package ec.edu.mentora.idn.infrastructure.messaging;

import ec.edu.mentora.idn.infrastructure.persistence.JdbcPersonProjection;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Ingests versioned person registration snapshots from the institution's Kafka installation. */
final class PersonProjectionConsumer {
  private final JdbcPersonProjection people;
  private final UUID institutionId;
  private final JsonMapper json = JsonMapper.builder().build();

  PersonProjectionConsumer(JdbcPersonProjection people, UUID institutionId) {
    this.people = people;
    this.institutionId = institutionId;
  }

  /** The institution whose people this consumer follows; it also names its consumer group. */
  public UUID institutionId() {
    return institutionId;
  }

  @KafkaListener(
      topics = "mp.b.persona.v1",
      groupId = "identity-people-#{__listener.institutionId()}")
  public void project(ConsumerRecord<String, String> message) {
    String payload = message.value();
    if (payload == null) {
      return;
    }
    JsonNode event = json.readTree(payload);
    if (!isRegistrationSnapshot(event)) {
      return;
    }
    JsonNode data = event.path("data");
    JsonNode registered = data.path("registered");
    JsonNode revision = data.path("revision");
    if (!registered.isBoolean()
        || !revision.isIntegralNumber()
        || !revision.canConvertToLong()
        || revision.asLong() <= 0) {
      throw new IllegalArgumentException("Invalid person registration snapshot");
    }
    String personText = data.path("personId").asString();
    UUID personId = UUID.fromString(personText);
    if (!personId.toString().equals(personText)
        || !(institutionId + ":" + personId).equals(message.key())) {
      throw new IllegalArgumentException("Invalid person registration key");
    }
    TenantContext.set(institutionId);
    try {
      people.apply(institutionId, personId, revision.asLong(), registered.asBoolean());
    } finally {
      TenantContext.clear();
    }
  }

  private boolean isRegistrationSnapshot(JsonNode event) {
    return "1.0".equals(event.path("specversion").asString())
        && "EVT-PEO-PersonaRegistroActualizado".equals(event.path("type").asString())
        && "urn:mentora:people-service".equals(event.path("source").asString())
        && institutionId.toString().equals(event.path("tenantid").asString());
  }
}

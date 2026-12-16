package ec.edu.mentora.platform.audit;

import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.outbox.OutboxMessage;
import ec.edu.mentora.platform.outbox.OutboxStore;
import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.platform.time.ClockProvider;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Supplier;
import tools.jackson.databind.json.JsonMapper;

/** Records a read of sensitive data before it happens, and stops it when that fails. */
@SuppressFBWarnings(
    value = "EI2",
    justification = "The constructor receives collaborators (ports), not values that can leak.")
public final class FailClosedAudit {

  /** The shared audit topic, of which audit-service is the only consumer. */
  public static final String TOPIC = "mp.audit.registro.v1";

  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final String service;
  private final String serviceName;
  private final OutboxStore outbox;
  private final ProducerSequence sequence;
  private final IdGenerator ids;
  private final ClockProvider clock;

  /**
   * Creates the recorder of one service.
   *
   * @param service the three letters of the service in the catalogue, such as {@code WEL}
   * @param serviceName its name, such as {@code wellbeing-service}
   */
  @SuppressWarnings("checkstyle:ParameterNumber") // Wiring of collaborators, not data.
  public FailClosedAudit(
      String service,
      String serviceName,
      OutboxStore outbox,
      ProducerSequence sequence,
      IdGenerator ids,
      ClockProvider clock) {
    this.service = service;
    this.serviceName = serviceName;
    this.outbox = outbox;
    this.sequence = sequence;
    this.ids = ids;
    this.clock = clock;
  }

  /**
   * Records the access of the current institution.
   *
   * @throws AccessNotAuditedException when it cannot be recorded, whatever the reason
   */
  public void record(SensitiveAccess access) {
    try {
      UUID tenant = TenantContext.require();
      UUID id = ids.newId();
      Instant at = clock.clock().instant();
      outbox.append(new OutboxMessage(id, TOPIC, envelope(tenant, id, at, access), at));
    } catch (RuntimeException failure) {
      throw new AccessNotAuditedException(failure);
    }
  }

  /** Records the access and only then reads; nothing is read when the record cannot be written. */
  public <T> T beforeReading(SensitiveAccess access, Supplier<T> read) {
    record(access);
    return read.get();
  }

  private String envelope(UUID tenant, UUID id, Instant at, SensitiveAccess access) {
    Map<String, Object> details = new LinkedHashMap<>();
    details.put("actorRoles", new TreeSet<>(access.actorRoles()));
    if (access.supportAccess()) {
      details.put("supportAccess", true);
    }
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("actorType", "USER");
    data.put("actorId", access.actorId());
    data.put("resourceType", access.resourceType());
    data.put("resourceId", access.resourceId());
    data.put("purpose", access.purpose());
    data.put("result", access.allowed() ? "ALLOWED" : "DENIED");
    data.put("details", details);
    Map<String, Object> envelope = new LinkedHashMap<>();
    envelope.put("specversion", "1.0");
    envelope.put("id", id);
    envelope.put("type", "EVT-" + service + "-AccesoDatosPersonalesRegistrado");
    envelope.put("source", "urn:mentora:" + serviceName);
    envelope.put("tenantid", tenant);
    envelope.put("time", at.toString());
    envelope.put("subject", access.resourceType() + "/" + access.resourceId());
    envelope.put("producerseq", sequence.next(tenant));
    envelope.put("data", data);
    return JSON.writeValueAsString(envelope);
  }
}

package ec.edu.mentora.platform.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ec.edu.mentora.platform.outbox.OutboxMessage;
import ec.edu.mentora.platform.outbox.OutboxStore;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class FailClosedAuditTest {

  private static final Instant NOW = Instant.parse("2026-12-14T12:00:00Z");
  private final List<OutboxMessage> written = new ArrayList<>();
  private final SensitiveAccess access =
      new SensitiveAccess(
          UUID.randomUUID(), Set.of("DEC"), "STUDENT", UUID.randomUUID(), "CASE", true, false);

  @AfterEach
  void leaveTheInstitution() {
    TenantContext.clear();
  }

  @Test
  void writesTheRecordBeforeItReads() {
    TenantContext.set(UUID.randomUUID());

    String read = audit(true).beforeReading(access, () -> "written=" + written.size());

    assertEquals("written=1", read);
    JsonNode envelope = JsonMapper.builder().build().readTree(written.getFirst().payload());
    assertEquals("EVT-WEL-AccesoDatosPersonalesRegistrado", envelope.get("type").asString());
    assertEquals("urn:mentora:wellbeing-service", envelope.get("source").asString());
    assertEquals(1, envelope.get("producerseq").asLong());
    assertEquals("ALLOWED", envelope.get("data").get("result").asString());
    assertEquals("DEC", envelope.get("data").get("details").get("actorRoles").get(0).asString());
    assertFalse(envelope.get("data").get("details").has("supportAccess"));
  }

  @Test
  void deniesTheReadWhenTheRecordCannotBeWritten() {
    TenantContext.set(UUID.randomUUID());
    AtomicBoolean read = new AtomicBoolean();

    assertThrows(
        AccessNotAuditedException.class,
        () -> audit(false).beforeReading(access, () -> read.getAndSet(true)));

    assertFalse(read.get());
  }

  @Test
  void deniesTheReadOutsideAnInstitution() {
    assertThrows(AccessNotAuditedException.class, () -> audit(true).record(access));
    assertTrue(written.isEmpty());
  }

  private FailClosedAudit audit(boolean works) {
    OutboxStore outbox =
        new OutboxStore() {
          @Override
          public void append(OutboxMessage message) {
            if (!works) {
              throw new IllegalStateException("the database is down");
            }
            written.add(message);
          }

          @Override
          public OutboxMessage[] pending(int limit) {
            return new OutboxMessage[0];
          }

          @Override
          public void markPublished(UUID id) {
            throw new UnsupportedOperationException();
          }
        };
    return new FailClosedAudit(
        "WEL",
        "wellbeing-service",
        outbox,
        tenant -> 1,
        UUID::randomUUID,
        () -> Clock.fixed(NOW, ZoneOffset.UTC));
  }
}

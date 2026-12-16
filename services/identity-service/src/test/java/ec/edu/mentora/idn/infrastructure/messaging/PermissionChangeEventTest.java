package ec.edu.mentora.idn.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.infrastructure.messaging.AccountEventConfiguration.AccountOutboxRelay;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcAccountOutbox;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcAccountOutbox.OutboxEvent;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcAccountOutbox.PermissionChange;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The envelope of {@code EVT-IDN-PermisosModificados}, as the account events contract says. */
class PermissionChangeEventTest {

  @Test
  @SuppressWarnings("unchecked")
  void publishesTheUserAndTheRoleAndNoPersonalData() {
    UUID institution = UUID.randomUUID();
    UUID event = UUID.randomUUID();
    UUID person = UUID.randomUUID();
    UUID account = UUID.randomUUID();
    UUID administrator = UUID.randomUUID();
    PermissionChange change =
        new PermissionChange(
            new OutboxEvent(event, person, account, "2026-12-13T10:00:00Z"),
            "DOC",
            null,
            null,
            null,
            "DOC",
            administrator);

    var sent = published(institution, person, change);

    assertThat(sent.path("specversion").asString()).isEqualTo("1.0");
    assertThat(sent.path("id").asString()).isEqualTo(event.toString());
    assertThat(sent.path("type").asString()).isEqualTo("EVT-IDN-PermisosModificados");
    assertThat(sent.path("source").asString()).isEqualTo("urn:mentora:identity-service");
    assertThat(sent.path("tenantid").asString()).isEqualTo(institution.toString());
    assertThat(sent.path("time").asString()).isEqualTo("2026-12-13T10:00:00Z");
    assertThat(sent.path("actor").asString()).isEqualTo(administrator.toString());
    assertThat(sent.path("data").size()).isEqualTo(4);
    assertThat(sent.path("data").path("personId").asString()).isEqualTo(person.toString());
    assertThat(sent.path("data").path("accountId").asString()).isEqualTo(account.toString());
    assertThat(sent.path("data").path("role").asString()).isEqualTo("DOC");
    assertThat(sent.path("data").path("after").asString()).isEqualTo("DOC");
    assertThat(sent.path("data").has("before")).isFalse();
  }

  /** Relays one change and answers the envelope that went to the topic, keyed by the person. */
  @SuppressWarnings("unchecked")
  private static JsonNode published(UUID institution, UUID person, PermissionChange change) {
    JdbcAccountOutbox outbox = mock(JdbcAccountOutbox.class);
    doAnswer(
            call -> {
              Consumer<PermissionChange> delivery = call.getArgument(1);
              delivery.accept(change);
              return true;
            })
        .when(outbox)
        .deliverPermissionChange(eq(institution), any());
    KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
    when(kafka.send(anyString(), anyString(), anyString()))
        .thenReturn(CompletableFuture.<SendResult<String, String>>completedFuture(null));

    new AccountOutboxRelay(outbox, kafka, institution).publishPending();

    ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
    verify(kafka).send(eq("mp.a.usuario.v1"), eq(institution + ":" + person), payload.capture());
    return JsonMapper.builder().build().readTree(payload.getValue());
  }

  @Test
  @SuppressWarnings("unchecked")
  void namesTheDirectPermissionInPlaceOfARole() {
    UUID institution = UUID.randomUUID();
    PermissionChange change =
        new PermissionChange(
            new OutboxEvent(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "2026-12-13T10:00:00Z"),
            null,
            "grd.grade.update",
            "GRANT",
            "c",
            "ci",
            null);
    JdbcAccountOutbox outbox = mock(JdbcAccountOutbox.class);
    doAnswer(
            call -> {
              Consumer<PermissionChange> delivery = call.getArgument(1);
              delivery.accept(change);
              return true;
            })
        .when(outbox)
        .deliverPermissionChange(eq(institution), any());
    KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
    when(kafka.send(anyString(), anyString(), anyString()))
        .thenReturn(CompletableFuture.<SendResult<String, String>>completedFuture(null));

    new AccountOutboxRelay(outbox, kafka, institution).publishPending();

    ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
    verify(kafka).send(eq("mp.a.usuario.v1"), anyString(), payload.capture());
    var sent = JsonMapper.builder().build().readTree(payload.getValue());
    assertThat(sent.has("actor")).isFalse();
    var data = sent.path("data");
    assertThat(data.size()).isEqualTo(6);
    assertThat(data.path("permission").asString()).isEqualTo("grd.grade.update");
    assertThat(data.path("effect").asString()).isEqualTo("GRANT");
    assertThat(data.path("before").asString()).isEqualTo("c");
    assertThat(data.path("after").asString()).isEqualTo("ci");
  }
}

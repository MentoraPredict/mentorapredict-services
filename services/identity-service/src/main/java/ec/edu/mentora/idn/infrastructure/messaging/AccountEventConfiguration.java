package ec.edu.mentora.idn.infrastructure.messaging;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.idn.infrastructure.persistence.InstitutionJdbc;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcAccountOutbox;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcAccountOutbox.OutboxEvent;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcAccountOutbox.PermissionChange;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcAccountOutbox.RoleDefinitionChange;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "mentora.events.enabled", havingValue = "true")
@EnableScheduling
class AccountEventConfiguration {
  @Bean
  @DependsOnDatabaseInitialization
  AccountOutboxRelay accountOutboxRelay(
      InstitutionJdbc db,
      KafkaTemplate<String, String> kafka,
      ReadInstallationUseCase installation) {
    return new AccountOutboxRelay(new JdbcAccountOutbox(db), kafka, installation.institutionId());
  }

  /** Publishes committed account events. The event ID stays the same on a retry. */
  static final class AccountOutboxRelay {
    static final String TOPIC = "mp.a.usuario.v1";
    private static final Logger LOG = LoggerFactory.getLogger(AccountOutboxRelay.class);
    private final JdbcAccountOutbox outbox;
    private final ConfirmedPublication publication;
    private final UUID institutionId;
    private final JsonMapper json = JsonMapper.builder().build();
    private boolean failing;

    AccountOutboxRelay(
        JdbcAccountOutbox outbox, KafkaTemplate<String, String> kafka, UUID institutionId) {
      this.outbox = outbox;
      this.publication = new ConfirmedPublication(kafka);
      this.institutionId = institutionId;
    }

    /**
     * Publishes over and over. A failure is retried on the next turn, so it is written once until
     * publishing works again.
     */
    @Scheduled(fixedDelayString = "${mentora.events.outbox-delay-ms:1000}")
    public void publishOnSchedule() {
      try {
        publishPending();
        if (failing) {
          failing = false;
          LOG.info("Account events are published again: topic={}", TOPIC);
        }
      } catch (ServiceUnavailableException unavailable) {
        if (!failing) {
          failing = true;
          LOG.error(
              "Account events not published, retrying: topic={} reason={}",
              TOPIC,
              unavailable.getMessage(),
              unavailable);
        }
      }
    }

    public void publishPending() {
      TenantContext.set(institutionId);
      try {
        // Revocations first: a failure with the other events must not delay them.
        outbox.deliverRevocation(
            institutionId, event -> send(event, "EVT-IDN-SesionesRevocadas", revocation(event)));
        outbox.deliverPermissionChange(
            institutionId,
            change ->
                send(
                    change.event(),
                    "EVT-IDN-PermisosModificados",
                    permissionChange(change),
                    change.actor()));
        outbox.deliverRoleDefinitionChange(institutionId, this::sendRoleDefinition);
        outbox.deliverAccount(
            institutionId, event -> send(event, "EVT-IDN-UsuarioCreado", account(event)));
        outbox.deliverInvitation(
            institutionId, event -> send(event, "EVT-IDN-InvitacionSolicitada", account(event)));
      } finally {
        TenantContext.clear();
      }
    }

    private static Map<String, Object> account(OutboxEvent event) {
      return Map.of("personId", event.personId(), "accountId", event.accountId());
    }

    private static Map<String, Object> permissionChange(PermissionChange change) {
      String role = change.role();
      Map<String, Object> data = new LinkedHashMap<>();
      data.put("personId", change.event().personId());
      data.put("accountId", change.event().accountId());
      data.put(
          role != null ? "role" : "permission",
          role != null ? role : Objects.requireNonNull(change.permission()));
      putIfPresent(data, "effect", change.effect());
      putIfPresent(data, "before", change.before());
      putIfPresent(data, "after", change.after());
      return data;
    }

    private static void putIfPresent(
        Map<String, Object> target, String key, @Nullable Object value) {
      if (value != null) {
        target.put(key, value);
      }
    }

    /** The data of a revocation, which happened at the moment up to which tokens are rejected. */
    private static Map<String, Object> revocation(OutboxEvent event) {
      return Map.of(
          "personId",
          event.personId(),
          "accountId",
          event.accountId(),
          "revokedBefore",
          event.occurredAt());
    }

    private void send(OutboxEvent event, String eventType, Map<String, Object> data) {
      send(event, eventType, data, null);
    }

    private void send(
        OutboxEvent event, String eventType, Map<String, Object> data, @Nullable UUID actor) {
      publish(event.eventId(), eventType, event.occurredAt(), event.personId(), data, actor);
    }

    /** No person is named: the key is the role, and a consumer forgets every answer it keeps. */
    private void sendRoleDefinition(RoleDefinitionChange change) {
      Map<String, Object> data = new LinkedHashMap<>();
      data.put("role", change.role());
      putIfPresent(data, "before", change.before());
      putIfPresent(data, "after", change.after());
      publish(
          change.eventId(),
          "EVT-IDN-PermisosModificados",
          change.occurredAt(),
          UUID.fromString(change.role().substring(change.role().indexOf(':') + 1)),
          data,
          change.actor());
    }

    @SuppressWarnings("checkstyle:ParameterNumber") // The attributes of a CloudEvent.
    private void publish(
        UUID eventId,
        String eventType,
        String occurredAt,
        UUID subject,
        Map<String, Object> data,
        @Nullable UUID actor) {
      Map<String, Object> envelope = new LinkedHashMap<>();
      envelope.put("specversion", "1.0");
      envelope.put("id", eventId);
      envelope.put("type", eventType);
      envelope.put("source", "urn:mentora:identity-service");
      envelope.put("tenantid", institutionId);
      envelope.put("time", occurredAt);
      putIfPresent(envelope, "actor", actor);
      envelope.put("data", data);
      publication.send(TOPIC, institutionId + ":" + subject, json.writeValueAsString(envelope));
    }

    /** Sends a message and returns only when the broker has acknowledged it. */
    private static final class ConfirmedPublication {
      private final KafkaTemplate<String, String> kafka;

      ConfirmedPublication(KafkaTemplate<String, String> kafka) {
        this.kafka = kafka;
      }

      void send(String topic, String key, String payload) {
        try {
          kafka.send(topic, key, payload).get(5, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
          Thread.currentThread().interrupt();
          throw new ServiceUnavailableException(
              "Account event publication interrupted", interrupted);
        } catch (ExecutionException | TimeoutException | KafkaException failed) {
          // With the broker down, send itself throws instead of answering a failed result.
          throw new ServiceUnavailableException("Account event could not be published", failed);
        }
      }
    }
  }
}

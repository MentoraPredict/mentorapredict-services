package ec.edu.mentora.idn.interfaces.events;

import ec.edu.mentora.idn.application.port.in.account.PersonAccountUseCase;
import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.idn.domain.account.PersonName.PersonRegistration;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Optional;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.listener.DefaultErrorHandler;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "mentora.events.enabled", havingValue = "true")
class PersonRegistrationConfiguration {
  private static final Logger LOG = LoggerFactory.getLogger(PersonRegistrationConfiguration.class);

  @Bean
  @DependsOnDatabaseInitialization
  PersonRegistrationListener personRegistrationListener(
      PersonAccountUseCase registrations, ReadInstallationUseCase installation) {
    return new PersonRegistrationListener(registrations, installation.institutionId());
  }

  /**
   * Retries an event as Spring does by default and, when it is skipped, writes it once: where it
   * was and the kind of failure, never its key, its content or the message of the failure.
   */
  @Bean
  DefaultErrorHandler kafkaErrorHandler() {
    DefaultErrorHandler handler =
        new DefaultErrorHandler(
            (event, failure) ->
                LOG.error(
                    "Event skipped after retries: topic={} partition={} offset={} cause={}",
                    event.topic(),
                    event.partition(),
                    event.offset(),
                    NestedExceptionUtils.getMostSpecificCause(failure).getClass().getSimpleName()));
    // The retries themselves are not news.
    handler.setLogLevel(KafkaException.Level.DEBUG);
    return handler;
  }

  /** Ingests versioned person registration snapshots from the institution's Kafka installation. */
  static final class PersonRegistrationListener {
    private final PersonAccountUseCase registrations;
    private final PersonRegistrationEvents events;
    private final UUID institutionId;

    PersonRegistrationListener(PersonAccountUseCase registrations, UUID institutionId) {
      this.registrations = registrations;
      this.events = new PersonRegistrationEvents(institutionId);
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
      Optional<PersonRegistration> registration = events.read(message.key(), message.value());
      registration.ifPresent(this::apply);
    }

    private void apply(PersonRegistration registration) {
      TenantContext.set(institutionId);
      try {
        registrations.applyRegistration(institutionId, registration);
      } finally {
        TenantContext.clear();
      }
    }

    /** Reads the events of the topic as the account events contract defines them. */
    static final class PersonRegistrationEvents {
      private final UUID institutionId;
      private final JsonMapper json = JsonMapper.builder().build();

      PersonRegistrationEvents(UUID institutionId) {
        this.institutionId = institutionId;
      }

      /**
       * Empty for a message that is not a registration snapshot of this institution.
       *
       * @throws IllegalArgumentException when it is one and its content is not valid
       */
      Optional<PersonRegistration> read(@Nullable String key, @Nullable String payload) {
        if (payload == null) {
          return Optional.empty();
        }
        JsonNode event = json.readTree(payload);
        if (!isRegistrationSnapshot(event)) {
          return Optional.empty();
        }
        JsonNode data = event.path("data");
        JsonNode registered = data.path("registered");
        JsonNode revision = data.path("revision");
        if (!registered.isBoolean()
            || !revision.isIntegralNumber()
            || !revision.canConvertToLong()) {
          throw new IllegalArgumentException("Invalid person registration snapshot");
        }
        String personText = data.path("personId").asString();
        UUID personId = UUID.fromString(personText);
        if (!personId.toString().equals(personText)
            || !(institutionId + ":" + personId).equals(key)) {
          throw new IllegalArgumentException("Invalid person registration key");
        }
        return Optional.of(
            new PersonRegistration(personId, revision.asLong(), registered.asBoolean()));
      }

      private boolean isRegistrationSnapshot(JsonNode event) {
        return "1.0".equals(event.path("specversion").asString())
            && "EVT-PEO-PersonaRegistroActualizado".equals(event.path("type").asString())
            && "urn:mentora:people-service".equals(event.path("source").asString())
            && institutionId.toString().equals(event.path("tenantid").asString());
      }
    }
  }
}

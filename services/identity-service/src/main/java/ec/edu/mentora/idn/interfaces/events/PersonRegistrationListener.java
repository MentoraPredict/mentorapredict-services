package ec.edu.mentora.idn.interfaces.events;

import ec.edu.mentora.idn.application.port.in.account.ApplyPersonRegistrationUseCase;
import ec.edu.mentora.idn.domain.account.PersonRegistration;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Optional;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;

/** Ingests versioned person registration snapshots from the institution's Kafka installation. */
final class PersonRegistrationListener {
  private final ApplyPersonRegistrationUseCase registrations;
  private final PersonRegistrationEvents events;
  private final UUID institutionId;

  PersonRegistrationListener(ApplyPersonRegistrationUseCase registrations, UUID institutionId) {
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
      registrations.execute(institutionId, registration);
    } finally {
      TenantContext.clear();
    }
  }
}

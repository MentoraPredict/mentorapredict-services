package ec.edu.mentora.idn.infrastructure.messaging;

import ec.edu.mentora.idn.infrastructure.persistence.InvitationDatabase;
import java.util.UUID;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Test support: an empty database, as a new installation finds it, and a real broker.
 * Testcontainers removes both when the test process ends.
 */
final class InstallationEventsEnvironment
    implements ApplicationContextInitializer<ConfigurableApplicationContext> {
  private static final InvitationDatabase DATABASE = new InvitationDatabase();
  private static final InvitationKafkaBroker BROKER = new InvitationKafkaBroker();

  @Override
  public void initialize(ConfigurableApplicationContext context) {
    DATABASE.startEmpty();
    try {
      BROKER.start();
    } catch (Exception failure) {
      throw new IllegalStateException("The broker did not start", failure);
    }
    TestPropertyValues.of(
            "DB_URL=" + DATABASE.url(),
            "DB_USER=idn_app",
            "DB_PASSWORD=idn_app",
            "DB_MIGRATION_USER=idn_migrator",
            "DB_MIGRATION_PASSWORD=idn_migrator",
            "spring.kafka.bootstrap-servers=" + BROKER.bootstrapServers())
        .applyTo(context);
  }

  /** Leaves an invitation of a person waiting to be published. */
  static void requestInvitation(UUID institution, UUID person) {
    DATABASE.seed(DATABASE.jdbc(), institution, person, UUID.randomUUID());
  }

  static InvitationKafkaConsumer.Message publishedEvent() {
    return BROKER.read();
  }
}

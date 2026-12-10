package ec.edu.mentora.idn.infrastructure.messaging;

import ec.edu.mentora.idn.infrastructure.messaging.AccountEventConfiguration.AccountOutboxRelay;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;

/** Creates the topic before testing publication. */
final class InvitationKafkaTopic {
  private InvitationKafkaTopic() {}

  static void create(String bootstrapServers) throws Exception {
    try (var admin = AdminClient.create(Map.of("bootstrap.servers", bootstrapServers))) {
      admin
          .createTopics(List.of(new NewTopic(AccountOutboxRelay.TOPIC, 1, (short) 1)))
          .all()
          .get(30, TimeUnit.SECONDS);
    }
  }
}

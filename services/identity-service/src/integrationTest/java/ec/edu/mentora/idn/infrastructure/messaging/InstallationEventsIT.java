package ec.edu.mentora.idn.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.test.context.ContextConfiguration;
import tools.jackson.databind.json.JsonMapper;

/** The whole service with events on, started for the first time on an empty database. */
@SpringBootTest(properties = "mentora.events.enabled=true")
@ContextConfiguration(initializers = InstallationEventsEnvironment.class)
class InstallationEventsIT {
  @Autowired private ReadInstallationUseCase installation;
  @Autowired private KafkaListenerEndpointRegistry listeners;

  @Test
  void theEventsCarryTheIdentifierGeneratedOnTheFirstStart() {
    UUID institution = installation.institutionId();
    UUID person = UUID.randomUUID();

    assertThat(listeners.getListenerContainers())
        .singleElement()
        .satisfies(
            container ->
                assertThat(container.getGroupId()).isEqualTo("identity-people-" + institution));

    InstallationEventsEnvironment.requestInvitation(institution, person);
    var message = InstallationEventsEnvironment.publishedEvent();

    assertThat(message.key()).isEqualTo(institution + ":" + person);
    assertThat(JsonMapper.builder().build().readTree(message.value()).path("tenantid").asString())
        .isEqualTo(institution.toString());
  }
}

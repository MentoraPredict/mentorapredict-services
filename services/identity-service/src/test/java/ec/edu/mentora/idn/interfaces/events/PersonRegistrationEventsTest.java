package ec.edu.mentora.idn.interfaces.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.domain.account.PersonName.PersonRegistration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import ec.edu.mentora.idn.interfaces.events.PersonRegistrationConfiguration.PersonRegistrationListener.PersonRegistrationEvents;

class PersonRegistrationEventsTest {
  private final UUID institution = UUID.randomUUID();
  private final UUID person = UUID.randomUUID();
  private final PersonRegistrationEvents events = new PersonRegistrationEvents(institution);

  @Test
  void readsASnapshotOfTheInstitution() {
    assertThat(events.read(institution + ":" + person, event(institution, 3)))
        .contains(new PersonRegistration(person, 3, true));
  }

  @Test
  void ignoresWhatIsNotASnapshotOfTheInstitution() {
    assertThat(events.read(institution + ":" + person, event(UUID.randomUUID(), 3))).isEmpty();
    assertThat(events.read(institution + ":" + person, null)).isEmpty();
  }

  @Test
  void rejectsASnapshotWithAnotherKeyOrWithoutAPositiveRevision() {
    assertThatThrownBy(() -> events.read(institution.toString(), event(institution, 3)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> events.read(institution + ":" + person, event(institution, 0)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private String event(UUID tenant, long revision) {
    return """
        {"specversion":"1.0","type":"EVT-PEO-PersonaRegistroActualizado",\
         "source":"urn:mentora:people-service","tenantid":"%s",\
         "data":{"personId":"%s","revision":%d,"registered":true}}\
        """
        .formatted(tenant, person, revision);
  }
}

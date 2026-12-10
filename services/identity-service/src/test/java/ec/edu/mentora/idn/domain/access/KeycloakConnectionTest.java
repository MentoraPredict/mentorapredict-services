package ec.edu.mentora.idn.domain.access;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.idn.domain.history.HistoryRecord.FieldChange;
import java.net.URI;
import org.junit.jupiter.api.Test;

class KeycloakConnectionTest {
  private static final KeycloakConnection BEFORE = connection("https://one", "school");

  @Test
  void recordsOnlyWhatChanged() {
    assertThat(connection("https://one/", "other").changesFrom(BEFORE, false))
        .containsExactly(new FieldChange("realm", "school", "other"));
  }

  @Test
  void recordsANewSecretWithoutItsValue() {
    assertThat(BEFORE.changesFrom(BEFORE, true))
        .containsExactly(new FieldChange("secret", null, null));
  }

  @Test
  void recordsEveryValueTheFirstTime() {
    assertThat(BEFORE.changesFrom(null, true))
        .extracting(FieldChange::field)
        .containsExactly("baseUrl", "publicUrl", "realm", "clientId", "secret");
  }

  private static KeycloakConnection connection(String address, String realm) {
    URI url = URI.create(address);
    return new KeycloakConnection(url, url, realm, "identity-service");
  }
}

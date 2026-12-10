package ec.edu.mentora.idn.domain.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.domain.access.AccessProviders;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ec.edu.mentora.idn.domain.account.KeycloakAccount.ExternalIdentity;

class ExternalIdentityTest {

  @ParameterizedTest
  @ValueSource(strings = {"", "   "})
  void aSubjectIsNeverBlank(String subject) {
    assertThatThrownBy(() -> new ExternalIdentity(UUID.randomUUID(), subject))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void aSubjectHasALimit() {
    String longest = "a".repeat(ExternalIdentity.MAX_SUBJECT_LENGTH);

    assertThat(new ExternalIdentity(UUID.randomUUID(), longest).subject()).isEqualTo(longest);
    assertThatThrownBy(() -> new ExternalIdentity(UUID.randomUUID(), longest + "a"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void theOwnAccountsProviderIsTheOneAnInstitutionStartsWith() {
    UUID institution = UUID.randomUUID();

    assertThat(AccessProviders.keycloakAccounts(institution).id())
        .isEqualTo(AccessProviders.ownAccountsId(institution));
  }
}

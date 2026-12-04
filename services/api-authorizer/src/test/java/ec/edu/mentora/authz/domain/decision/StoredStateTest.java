package ec.edu.mentora.authz.domain.decision;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.authz.domain.token.AccessToken;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class StoredStateTest {
  private static final long ISSUED = 1_800_000_000L;

  private final AccessToken token =
      new AccessToken(UUID.randomUUID(), UUID.randomUUID(), "session", "token", "key", ISSUED);
  private final String installation = token.institutionId().toString();

  @Test
  void letsThroughAnActiveInstitutionWithoutRevocations() {
    assertThat(state("1", installation, null).refusalOf(token)).isEmpty();
  }

  @Test
  void isUnavailableWithoutTheMarkOrTheInstallation() {
    assertThat(state(null, installation, null).refusalOf(token)).contains(Reason.STATE_UNAVAILABLE);
    assertThat(state("0", installation, null).refusalOf(token)).contains(Reason.STATE_UNAVAILABLE);
    assertThat(state("1", null, null).refusalOf(token)).contains(Reason.STATE_UNAVAILABLE);
  }

  @Test
  void refusesTheTokenOfAnotherInstitution() {
    assertThat(state("1", UUID.randomUUID().toString(), null).refusalOf(token))
        .contains(Reason.OTHER_INSTITUTION);
  }

  @ParameterizedTest
  @CsvSource({"1800000000, REVOKED", "1800000001, REVOKED", "later, STATE_UNAVAILABLE"})
  void appliesTheRevocationOfTheUser(String revokedBefore, Reason reason) {
    assertThat(state("1", installation, revokedBefore).refusalOf(token)).contains(reason);
  }

  @Test
  void letsThroughATokenIssuedAfterTheRevocation() {
    assertThat(state("1", installation, "1799999999").refusalOf(token)).isEmpty();
  }

  @Test
  void refusesAClosedSession() {
    var closed = new StoredState("1", installation, null, "1", "ACTIVE");

    assertThat(closed.refusalOf(token)).contains(Reason.REVOKED);
  }

  @ParameterizedTest
  @CsvSource(
      value = {"SUSPENDED", "active", "null"},
      nullValues = "null")
  void allowsOnlyAnActiveInstitution(String institution) {
    var stored = new StoredState("1", installation, null, null, institution);

    assertThat(stored.refusalOf(token)).contains(Reason.INSTITUTION_NOT_ACTIVE);
  }

  private static StoredState state(
      @Nullable String ready, @Nullable String installation, @Nullable String revokedBefore) {
    return new StoredState(ready, installation, revokedBefore, null, "ACTIVE");
  }
}

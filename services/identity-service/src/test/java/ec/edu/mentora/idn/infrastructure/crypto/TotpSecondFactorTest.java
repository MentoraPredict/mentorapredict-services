package ec.edu.mentora.idn.infrastructure.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.SecondFactorEnrollment;
import ec.edu.mentora.idn.infrastructure.crypto.EmergencyBootstrapConfiguration.InstallationBootstrapSecret;
import ec.edu.mentora.idn.infrastructure.crypto.EmergencySecretsConfiguration.SecondFactors.TotpSecondFactor;
import ec.edu.mentora.idn.infrastructure.crypto.EmergencySecretsConfiguration.SecondFactors.TotpSecondFactor.Totp;
import ec.edu.mentora.idn.infrastructure.crypto.ProviderSecretProtection.SecretSeal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TotpSecondFactorTest {
  private static final Instant NOW = Instant.ofEpochSecond(3_000);

  private final SecretSeal seal = new SecretSeal(new byte[32]);
  private final TotpSecondFactor factor = new TotpSecondFactor(seal);
  private final UUID account = UUID.randomUUID();
  private final SecondFactorEnrollment enrollment = factor.enrol(account, "rector");

  @Test
  void acceptsTheCodeOfTheStepAndOfItsNeighbours() {
    byte[] secret = seal.open(enrollment.sealed(), account.toString());
    long step = NOW.getEpochSecond() / Totp.PERIOD_SECONDS;

    assertThat(match(Totp.code(secret, step))).hasValue(step);
    assertThat(match(Totp.code(secret, step - 1))).hasValue(step - 1);
    assertThat(match(Totp.code(secret, step + 3))).isEmpty();
  }

  @Test
  void theStoredValueDoesNotShowTheSecretNorOpenForAnotherAccount() {
    assertThat(enrollment.sealed()).doesNotContain(enrollment.secret());
    assertThat(enrollment.provisioningUri()).contains("secret=" + enrollment.secret());
    assertThatThrownBy(() -> seal.open(enrollment.sealed(), UUID.randomUUID().toString()))
        .isInstanceOf(ServiceUnavailableException.class);
  }

  @Test
  void theKeyHasThirtyTwoBytesAndTheBootstrapSecretIsLong() {
    assertThatThrownBy(() -> new SecretSeal(new byte[16]))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> new EmergencySettings("", "short"))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void onlyTheBootstrapSecretOfTheInstallationMatches() {
    String secret = "x".repeat(32);
    InstallationBootstrapSecret bootstrap =
        new InstallationBootstrapSecret(new EmergencySettings("", secret));

    assertThat(bootstrap.matches(secret)).isTrue();
    assertThat(bootstrap.matches(secret + "x")).isFalse();
    assertThat(new InstallationBootstrapSecret(new EmergencySettings("", "")).matches(""))
        .isFalse();
  }

  private java.util.OptionalLong match(String code) {
    return factor.matchingStep(account, enrollment.sealed(), code, NOW);
  }
}

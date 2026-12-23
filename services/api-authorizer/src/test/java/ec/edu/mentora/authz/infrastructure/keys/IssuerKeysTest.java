package ec.edu.mentora.authz.infrastructure.keys;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.JOSEException;
import ec.edu.mentora.authz.domain.decision.Reason;
import ec.edu.mentora.authz.domain.decision.RefusalException;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/** When the key set of an issuer is downloaded. */
final class IssuerKeysTest {
  private final TestIssuer issuer = new TestIssuer();
  private final MovableClock clock = new MovableClock();
  private final NimbusTokenSignature signatures = issuer.signatures(clock);
  private final String token = issuer.token(TestIssuer.KEY);

  IssuerKeysTest() throws JOSEException {}

  @Test
  void downloadsAgainForAnUnknownKeyAtMostEveryHalfMinute() throws JOSEException {
    signatures.verify(token);
    String unknown = issuer.token("unknown");

    refuses(unknown, Reason.UNTRUSTED_TOKEN);
    assertThat(issuer.downloads()).isEqualTo(1);

    clock.advance(Duration.ofSeconds(30));
    refuses(unknown, Reason.UNTRUSTED_TOKEN);
    refuses(unknown, Reason.UNTRUSTED_TOKEN);
    assertThat(issuer.downloads()).isEqualTo(2);
  }

  @Test
  void keepsTheKeysForTenMinutesWhileTheyCannotBeDownloaded() {
    signatures.verify(token);
    issuer.takeDown(true);

    clock.advance(Duration.ofSeconds(599));
    assertThat(signatures.verify(token).keyId()).isEqualTo(TestIssuer.KEY);

    clock.advance(Duration.ofSeconds(1));
    refuses(token, Reason.KEYS_UNAVAILABLE);
  }

  @Test
  void recoversOnceTheKeysCanBeDownloaded() {
    issuer.takeDown(true);
    refuses(token, Reason.KEYS_UNAVAILABLE);
    issuer.takeDown(false);
    refuses(token, Reason.KEYS_UNAVAILABLE);

    clock.advance(Duration.ofSeconds(30));

    assertThat(signatures.verify(token).keyId()).isEqualTo(TestIssuer.KEY);
  }

  private void refuses(String refused, Reason reason) {
    assertThatThrownBy(() -> signatures.verify(refused))
        .isInstanceOfSatisfying(
            RefusalException.class, thrown -> assertThat(thrown.reason()).isEqualTo(reason));
  }
}

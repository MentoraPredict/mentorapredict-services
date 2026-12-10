package ec.edu.mentora.idn.domain.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import ec.edu.mentora.idn.domain.session.PendingSignIn.CodeChallenge;

class CodeChallengeTest {
  /** The example of RFC 7636, appendix B. */
  private static final String VERIFIER = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk";

  private static final CodeChallenge CHALLENGE =
      new CodeChallenge("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM");

  @Test
  void isProvenByItsVerifierOnly() {
    assertThat(CHALLENGE.provenBy(VERIFIER)).isTrue();
    assertThat(CHALLENGE.provenBy(VERIFIER.replace('d', 'e'))).isFalse();
    assertThat(CHALLENGE.provenBy("short")).isFalse();
  }

  @Test
  void acceptsOnlyTheShapeOfAnS256Challenge() {
    assertThatThrownBy(() -> new CodeChallenge("plain-text"))
        .isInstanceOf(IllegalArgumentException.class);
  }
}

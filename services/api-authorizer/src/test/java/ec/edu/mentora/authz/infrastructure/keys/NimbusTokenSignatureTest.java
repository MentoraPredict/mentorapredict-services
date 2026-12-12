package ec.edu.mentora.authz.infrastructure.keys;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import ec.edu.mentora.authz.domain.decision.Reason;
import ec.edu.mentora.authz.domain.decision.RefusalException;
import org.junit.jupiter.api.Test;

class NimbusTokenSignatureTest {
  private final TestIssuer issuer = new TestIssuer();
  private final NimbusTokenSignature signatures = issuer.signatures(new MovableClock());

  NimbusTokenSignatureTest() throws JOSEException {}

  @Test
  void verifiesATokenOfATrustedIssuer() throws JOSEException {
    var verified = signatures.verify(issuer.token(TestIssuer.KEY));

    assertThat(verified.keyId()).isEqualTo(TestIssuer.KEY);
    assertThat(verified.claims()).containsEntry("iss", TestIssuer.NAME);
  }

  @Test
  void doesNotDownloadAnythingForAnUnknownIssuer() throws JOSEException {
    refuses(issuer.token(TestIssuer.KEY, "https://elsewhere.example"), Reason.UNTRUSTED_TOKEN);

    assertThat(issuer.downloads()).isZero();
  }

  @Test
  void refusesTheSignatureOfAnotherKey() throws JOSEException {
    refuses(new TestIssuer().token(TestIssuer.KEY), Reason.UNTRUSTED_TOKEN);
  }

  @Test
  void refusesAnotherAlgorithm() throws JOSEException {
    var shared = new MACSigner("a-shared-secret-of-thirty-two-bytes!");

    refuses(
        TestIssuer.signed(shared, JWSAlgorithm.HS256, TestIssuer.KEY, TestIssuer.NAME),
        Reason.UNTRUSTED_TOKEN);
  }

  @Test
  void refusesWhatIsNotASignedToken() {
    var unsigned = new PlainJWT(new JWTClaimsSet.Builder().issuer(TestIssuer.NAME).build());

    refuses("not.a.token", Reason.MALFORMED_TOKEN);
    refuses(unsigned.serialize(), Reason.MALFORMED_TOKEN);
  }

  private void refuses(String token, Reason reason) {
    assertThatThrownBy(() -> signatures.verify(token))
        .isInstanceOfSatisfying(
            RefusalException.class, refused -> assertThat(refused.reason()).isEqualTo(reason));
  }
}

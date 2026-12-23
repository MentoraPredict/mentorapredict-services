package ec.edu.mentora.authz.domain.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.authz.domain.decision.RefusalException;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A claim of another type, or a trusted issuer that is not safe to use, is refused. */
class ClaimReaderTest {
  private final ClaimReader claims =
      new ClaimReader(
          Map.of("empty", "", "number", 12, "list", List.of("a", ""), "aud", List.of("mentora")));

  @Test
  void aClaimMustHaveTheTypeOfTheContract() {
    assertThat(claims.has("number")).isTrue();
    assertThat(claims.has("missing")).isFalse();
    assertThat(claims.seconds("number")).isEqualTo(12);
    assertThatThrownBy(() -> claims.text("empty")).isInstanceOf(RefusalException.class);
    assertThatThrownBy(() -> claims.text("number")).isInstanceOf(RefusalException.class);
    assertThatThrownBy(() -> claims.seconds("empty")).isInstanceOf(RefusalException.class);
    assertThatThrownBy(() -> claims.requireTexts("list")).isInstanceOf(RefusalException.class);
    assertThatThrownBy(() -> claims.requireTexts("number")).isInstanceOf(RefusalException.class);
  }

  @Test
  void theAudienceMustBeNamed() {
    claims.requireAudience("mentora");

    assertThatThrownBy(() -> claims.requireAudience("other")).isInstanceOf(RefusalException.class);
  }

  @Test
  void anIssuerNeedsANameHttpsKeysAndAShortLifetime() {
    URI keys = URI.create("https://sso.example.test/keys");

    assertThatThrownBy(() -> new TrustedIssuer(" ", keys, "mentora", Duration.ofMinutes(5)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () ->
                new TrustedIssuer(
                    "issuer",
                    URI.create("http://sso.example.test/keys"),
                    "mentora",
                    Duration.ofMinutes(5)))
        .hasMessageContaining("HTTPS");
    assertThatThrownBy(() -> new TrustedIssuer("issuer", keys, "mentora", Duration.ofMinutes(6)))
        .hasMessageContaining("300 seconds");
    assertThatThrownBy(() -> new TrustedIssuer("issuer", keys, "mentora", Duration.ZERO))
        .hasMessageContaining("300 seconds");
  }
}

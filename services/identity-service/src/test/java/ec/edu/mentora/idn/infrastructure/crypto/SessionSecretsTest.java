package ec.edu.mentora.idn.infrastructure.crypto;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import ec.edu.mentora.idn.infrastructure.crypto.LocalAccountSecretsConfiguration.BundledPasswordBlocklist;
import ec.edu.mentora.idn.infrastructure.crypto.LocalAccountSecretsConfiguration.Sha256RefreshTokens;

class SessionSecretsTest {

  @Test
  void refusesACommonPasswordInAnyCase() {
    var blocklist = BundledPasswordBlocklist.load();

    assertThat(blocklist.contains("password123".toCharArray())).isTrue();
    assertThat(blocklist.contains("PassWord123".toCharArray())).isTrue();
    assertThat(blocklist.contains("mi clave larga 2026".toCharArray())).isFalse();
  }

  @Test
  void everyRenewalTokenIsNewAndOnlyItsHashIdentifiesIt() {
    var tokens = new Sha256RefreshTokens();

    var first = tokens.next();
    var second = tokens.next();

    assertThat(first.value()).isNotEqualTo(second.value()).hasSizeGreaterThanOrEqualTo(43);
    assertThat(first.hash()).matches("[0-9a-f]{64}").isEqualTo(tokens.hashOf(first.value()));
    assertThat(first.toString()).doesNotContain(first.value());
  }
}

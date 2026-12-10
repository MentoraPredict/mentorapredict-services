package ec.edu.mentora.idn.infrastructure.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.jwk.JWK;
import java.nio.file.Path;
import java.security.KeyPair;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ec.edu.mentora.idn.infrastructure.crypto.TokenIssuingConfiguration.SigningKeys;

class SigningKeysTest {
  private static final KeyPair PAIR = PemFiles.keyPair(2048);

  @Test
  void publishesOnlyPublicKeysWithTheSigningOneFirst(@TempDir Path directory) {
    String signing = PemFiles.privateKey(directory, PAIR);
    String previous = PemFiles.publicKey(directory, PemFiles.keyPair(2048));

    SigningKeys keys = SigningKeys.load(settings(signing, List.of(previous, " ")));

    assertThat(keys.published().getKeys()).hasSize(2).noneMatch(JWK::isPrivate);
    assertThat(keys.published().getKeys().getFirst().getKeyID()).isEqualTo(keys.currentKeyId());
    assertThat(keys.signing().getKeys()).singleElement().matches(JWK::isPrivate);
  }

  @Test
  void theIdentifierDependsOnlyOnTheKey(@TempDir Path directory) {
    String signing = PemFiles.privateKey(directory, PAIR);

    assertThat(SigningKeys.load(settings(signing, List.of())).currentKeyId())
        .isEqualTo(SigningKeys.load(settings(signing, List.of())).currentKeyId());
  }

  @Test
  void refusesAShortKeyOrAFileThatIsNotAKey(@TempDir Path directory) {
    String shortKey = PemFiles.privateKey(directory, PemFiles.keyPair(1024));
    String notAPrivateKey = PemFiles.publicKey(directory, PAIR);

    assertThatThrownBy(() -> SigningKeys.load(settings(shortKey, List.of())))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("2048");
    assertThatThrownBy(() -> SigningKeys.load(settings(notAPrivateKey, List.of())))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> SigningKeys.load(settings("missing.pem", List.of())))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void theIssuerAndItsKeyGoTogether() {
    assertThatThrownBy(() -> new TokenIssuerSettings("http://identity.test", "", List.of()))
        .isInstanceOf(IllegalStateException.class);
    assertThat(new TokenIssuerSettings("", "", List.of()).enabled()).isFalse();
  }

  private static TokenIssuerSettings settings(String signingKey, List<String> published) {
    return new TokenIssuerSettings("http://identity.test", signingKey, published);
  }
}

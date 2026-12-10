package ec.edu.mentora.idn.infrastructure.crypto;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.util.ArrayList;
import java.util.List;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.spec.RSAPublicKeySpec;
import org.springframework.security.converter.RsaKeyConverters;

/**
 * The key that signs and the keys that are published. Each key is identified by its thumbprint, so
 * the identifier never has to be configured.
 */
final class SigningKeys {
  private static final int MIN_BITS = 2048;

  private final RSAKey current;
  private final JWKSet published;

  private SigningKeys(RSAKey current, List<JWK> published) {
    this.current = current;
    this.published = new JWKSet(published);
  }

  static SigningKeys load(TokenIssuerSettings settings) {
    RSAPrivateCrtKey privateKey = PemKeys.privateKey(settings.signingKey());
    RSAKey publicPart = identified(PemKeys.publicPartOf(privateKey));
    RSAKey current = new RSAKey.Builder(publicPart).privateKey(privateKey).build();
    List<JWK> published = new ArrayList<>();
    published.add(publicPart);
    for (String file : settings.publishedKeys()) {
      published.add(identified(PemKeys.publicKey(file)));
    }
    return new SigningKeys(current, published);
  }

  /** The private key that signs new tokens. */
  JWKSet signing() {
    return new JWKSet(current);
  }

  /** Public keys only: the current one first. */
  JWKSet published() {
    return published;
  }

  String currentKeyId() {
    return current.getKeyID();
  }

  private static RSAKey identified(RSAPublicKey key) {
    if (key.getModulus().bitLength() < MIN_BITS) {
      throw new IllegalStateException("Signing keys need at least 2048 bits");
    }
    try {
      return new RSAKey.Builder(key).keyIDFromThumbprint().build();
    } catch (JOSEException failure) {
      throw new IllegalStateException(failure);
    }
  }

  /** Reads RSA keys from PEM files. Errors name the file, never its content. */
  private static final class PemKeys {
    private PemKeys() {}

    static RSAPrivateCrtKey privateKey(String file) {
      try (InputStream content = Files.newInputStream(Path.of(file))) {
        if (RsaKeyConverters.pkcs8().convert(content) instanceof RSAPrivateCrtKey key) {
          return key;
        }
        throw new IllegalStateException("The key does not carry its public part: " + file);
      } catch (IOException | IllegalArgumentException unreadable) {
        throw new IllegalStateException("Cannot read the private key " + file, unreadable);
      }
    }

    static RSAPublicKey publicKey(String file) {
      try (InputStream content = Files.newInputStream(Path.of(file))) {
        RSAPublicKey key = RsaKeyConverters.x509().convert(content);
        if (key == null) {
          throw new IllegalStateException("Cannot read the public key " + file);
        }
        return key;
      } catch (IOException | IllegalArgumentException unreadable) {
        throw new IllegalStateException("Cannot read the public key " + file, unreadable);
      }
    }

    static RSAPublicKey publicPartOf(RSAPrivateCrtKey key) {
      try {
        return (RSAPublicKey)
            KeyFactory.getInstance("RSA")
                .generatePublic(new RSAPublicKeySpec(key.getModulus(), key.getPublicExponent()));
      } catch (GeneralSecurityException impossible) {
        throw new IllegalStateException(impossible);
      }
    }
  }
}

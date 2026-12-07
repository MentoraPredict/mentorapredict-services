package ec.edu.mentora.idn.infrastructure.crypto;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;
import org.springframework.security.converter.RsaKeyConverters;

/** Reads RSA keys from PEM files. Errors name the file, never its content. */
final class PemKeys {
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

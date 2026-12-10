package ec.edu.mentora.idn.infrastructure.crypto;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.provider.ProviderSecretProtectionPort;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Encrypts provider credentials with a separately configured installation key. */
@Component
final class ProviderSecretProtection implements ProviderSecretProtectionPort {
  private final String keyFile;

  ProviderSecretProtection(@Value("${mentora.provider-secrets.key-file:}") String keyFile) {
    this.keyFile = keyFile;
  }

  @Override
  public String protect(UUID institutionId, String secret) {
    return seal().seal(secret.getBytes(StandardCharsets.UTF_8), owner(institutionId));
  }

  @Override
  public String recover(UUID institutionId, String protectedSecret) {
    return new String(seal().open(protectedSecret, owner(institutionId)), StandardCharsets.UTF_8);
  }

  private SecretSeal seal() {
    if (keyFile.isBlank()) {
      throw new ServiceUnavailableException("Provider secret protection is not configured");
    }
    try {
      String encoded = Files.readString(Path.of(keyFile), StandardCharsets.US_ASCII).strip();
      return new SecretSeal(Base64.getDecoder().decode(encoded));
    } catch (IOException | IllegalArgumentException | IllegalStateException failure) {
      throw new ServiceUnavailableException("Provider secret protection is unavailable", failure);
    }
  }

  private static String owner(UUID institutionId) {
    return "keycloak-client-secret:" + institutionId;
  }

  /**
   * Encrypts small secrets with AES-256-GCM. The owner is authenticated with the text, so a stored
   * value copied to another account cannot be opened.
   */
  static final class SecretSeal {
    private static final int KEY_BYTES = 32;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final String VERSION = "v1:";

    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    SecretSeal(byte[] key) {
      if (key.length != KEY_BYTES) {
        throw new IllegalStateException("The key that protects the secrets must have 32 bytes");
      }
      this.key = new SecretKeySpec(key, "AES");
    }

    String seal(byte[] secret, String owner) {
      byte[] nonce = new byte[NONCE_BYTES];
      random.nextBytes(nonce);
      byte[] encrypted = run(Cipher.ENCRYPT_MODE, nonce, secret, owner);
      byte[] all =
          ByteBuffer.allocate(nonce.length + encrypted.length).put(nonce).put(encrypted).array();
      return VERSION + Base64.getEncoder().encodeToString(all);
    }

    byte[] open(String sealed, String owner) {
      if (!sealed.startsWith(VERSION)) {
        throw new ServiceUnavailableException("Unknown format of a stored secret");
      }
      byte[] all = Base64.getDecoder().decode(sealed.substring(VERSION.length()));
      return run(
          Cipher.DECRYPT_MODE,
          Arrays.copyOf(all, NONCE_BYTES),
          Arrays.copyOfRange(all, NONCE_BYTES, all.length),
          owner);
    }

    private byte[] run(int mode, byte[] nonce, byte[] input, String owner) {
      try {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, nonce));
        cipher.updateAAD(owner.getBytes(StandardCharsets.UTF_8));
        return cipher.doFinal(input);
      } catch (GeneralSecurityException failure) {
        throw new ServiceUnavailableException(
            "A stored secret cannot be protected or opened", failure);
      }
    }
  }
}

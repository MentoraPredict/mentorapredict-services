package ec.edu.mentora.idn.infrastructure.crypto;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Encrypts small secrets with AES-256-GCM. The owner is authenticated with the text, so a stored
 * value copied to another account cannot be opened.
 */
final class SecretSeal {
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

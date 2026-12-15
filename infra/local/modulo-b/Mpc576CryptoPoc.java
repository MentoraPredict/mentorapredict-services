import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** In-memory feasibility experiment; no production format, key management or PEO integration. */
public final class Mpc576CryptoPoc {
  private static final int NONCE_BYTES = 12;
  private static final int TAG_BITS = 128;
  private static final String FAILURE = "Ciphertext could not be authenticated";
  private static final SecureRandom RANDOM = new SecureRandom();

  private record Sealed(byte[] nonce, byte[] ciphertext) {}

  private static SecretKey newKey() throws GeneralSecurityException {
    KeyGenerator generator = KeyGenerator.getInstance("AES");
    generator.init(256, RANDOM);
    return generator.generateKey();
  }

  private static Sealed seal(SecretKey key, UUID tenant, byte[] plaintext)
      throws GeneralSecurityException {
    byte[] nonce = new byte[NONCE_BYTES];
    RANDOM.nextBytes(nonce);
    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, nonce));
    cipher.updateAAD(tenant.toString().getBytes(StandardCharsets.US_ASCII));
    return new Sealed(nonce, cipher.doFinal(plaintext));
  }

  private static byte[] open(SecretKey key, UUID tenant, Sealed sealed) {
    try {
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, sealed.nonce()));
      cipher.updateAAD(tenant.toString().getBytes(StandardCharsets.US_ASCII));
      return cipher.doFinal(sealed.ciphertext());
    } catch (GeneralSecurityException failure) {
      // No plaintext, key, ciphertext or provider details are exposed to the caller.
      throw new IllegalStateException(FAILURE);
    }
  }

  private static void rejected(String label, SecretKey key, UUID tenant, Sealed sealed) {
    try {
      open(key, tenant, sealed);
      throw new AssertionError(label + " unexpectedly accepted");
    } catch (IllegalStateException expected) {
      if (!FAILURE.equals(expected.getMessage()) || expected.getCause() != null) {
        throw new AssertionError("Unsafe error response");
      }
      System.out.println("PASS " + label);
    }
  }

  public static void main(String[] args) throws GeneralSecurityException {
    SecretKey key = newKey();
    SecretKey wrongKey = newKey();
    UUID tenant = UUID.randomUUID();
    UUID otherTenant = UUID.randomUUID();
    byte[] plaintext = "synthetic payload".getBytes(StandardCharsets.UTF_8);
    Sealed encrypted = seal(key, tenant, plaintext);
    if (!Arrays.equals(plaintext, open(key, tenant, encrypted))) {
      throw new AssertionError("Round trip failed");
    }
    System.out.println("PASS AES-256-GCM round trip");
    rejected("wrong key", wrongKey, tenant, encrypted);
    rejected("wrong tenant AAD", key, otherTenant, encrypted);
    byte[] modifiedCiphertext = encrypted.ciphertext().clone();
    modifiedCiphertext[0] ^= 1;
    rejected("modified ciphertext", key, tenant, new Sealed(encrypted.nonce(), modifiedCiphertext));
    byte[] modifiedTag = encrypted.ciphertext().clone();
    modifiedTag[modifiedTag.length - 1] ^= 1;
    rejected("modified authentication tag", key, tenant, new Sealed(encrypted.nonce(), modifiedTag));
    byte[] modifiedNonce = encrypted.nonce().clone();
    modifiedNonce[0] ^= 1;
    rejected("modified nonce", key, tenant, new Sealed(modifiedNonce, encrypted.ciphertext()));
    Set<String> seen = new HashSet<>();
    for (int i = 0; i < 1000; i++) {
      Sealed sample = seal(key, tenant, plaintext);
      if (sample.nonce().length != NONCE_BYTES
          || !seen.add(Base64.getEncoder().encodeToString(sample.nonce()))) {
        throw new AssertionError("Unexpected nonce length or repetition");
      }
    }
    System.out.println("PASS 1000 generated nonces have expected length and no observed repeats");
    System.out.println("PASS authentication failures return a generic error without a cause");
  }
}

package ec.edu.mentora.idn.infrastructure.crypto;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;

/** Test support: writes throwaway RSA keys as PEM files. */
public final class PemFiles {
  private PemFiles() {}

  public static KeyPair keyPair(int bits) {
    try {
      KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
      generator.initialize(bits);
      return generator.generateKeyPair();
    } catch (GeneralSecurityException failure) {
      throw new IllegalStateException(failure);
    }
  }

  public static String privateKey(Path directory, KeyPair pair) {
    return write(directory, "PRIVATE KEY", pair.getPrivate());
  }

  public static String publicKey(Path directory, KeyPair pair) {
    return write(directory, "PUBLIC KEY", pair.getPublic());
  }

  private static String write(Path directory, String type, Key key) {
    String body =
        Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
            .encodeToString(key.getEncoded());
    try {
      Path file = Files.createTempFile(directory, "key", ".pem");
      Files.writeString(
          file, "-----BEGIN " + type + "-----\n" + body + "\n-----END " + type + "-----\n");
      return file.toString();
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }
}

package ec.edu.mentora.idn.interfaces.security;

import ec.edu.mentora.idn.infrastructure.crypto.PemFiles;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

/** Gives the service its own issuer with a throwaway signing key. */
final class OwnIssuerInitializer
    implements ApplicationContextInitializer<ConfigurableApplicationContext> {
  static final String ISSUER = "http://identity.test";

  @Override
  public void initialize(ConfigurableApplicationContext context) {
    TestPropertyValues.of(
            "mentora.token-issuer.issuer=" + ISSUER,
            "mentora.token-issuer.signing-key=" + signingKey())
        .applyTo(context);
  }

  private static String signingKey() {
    try {
      Path directory = Files.createTempDirectory("identity-keys");
      directory.toFile().deleteOnExit();
      String file = PemFiles.privateKey(directory, PemFiles.keyPair(2048));
      Path.of(file).toFile().deleteOnExit();
      return file;
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }
}

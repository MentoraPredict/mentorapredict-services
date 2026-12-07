package ec.edu.mentora.idn.infrastructure.crypto;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.emergency.SecondFactorEnrollment;
import ec.edu.mentora.idn.application.port.out.emergency.SecondFactorPort;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Base64;
import java.util.OptionalLong;
import java.util.UUID;

/** Chooses the second factor of the installation from its settings. */
final class SecondFactors {
  private SecondFactors() {}

  static SecondFactorPort of(EmergencySettings settings) {
    return settings.secretsKeyFile().isBlank()
        ? new NotConfigured()
        : new TotpSecondFactor(new SecretSeal(key(settings.secretsKeyFile())));
  }

  private static byte[] key(String file) {
    try {
      String text = Files.readString(Path.of(file), StandardCharsets.US_ASCII);
      return Base64.getDecoder().decode(text.strip());
    } catch (IOException | IllegalArgumentException unreadable) {
      throw new IllegalStateException("Cannot read the key " + file, unreadable);
    }
  }

  /** Without a key there are no emergency accounts. */
  private static final class NotConfigured implements SecondFactorPort {
    @Override
    public SecondFactorEnrollment enrol(UUID accountId, String accountName) {
      throw unavailable();
    }

    @Override
    public OptionalLong matchingStep(UUID accountId, String sealed, String code, Instant moment) {
      throw unavailable();
    }

    private static ServiceUnavailableException unavailable() {
      return new ServiceUnavailableException("Emergency accounts are not configured");
    }
  }
}

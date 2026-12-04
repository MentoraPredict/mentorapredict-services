package ec.edu.mentora.idn.infrastructure.crypto;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings of the emergency accounts.
 *
 * @param secretsKeyFile file with a base64 key of 32 bytes that encrypts the second factors. Empty
 *     means the installation has no emergency accounts
 * @param bootstrapSecret random secret of at least 32 characters that creates the first emergency
 *     account. Empty means none can be created
 */
@ConfigurationProperties("mentora.emergency")
record EmergencySettings(
    @DefaultValue("") String secretsKeyFile, @DefaultValue("") String bootstrapSecret) {
  private static final int MIN_SECRET = 32;

  EmergencySettings {
    if (!bootstrapSecret.isBlank() && bootstrapSecret.length() < MIN_SECRET) {
      throw new IllegalStateException("The bootstrap secret needs at least 32 characters");
    }
  }

  @Override
  public String toString() {
    return "EmergencySettings[redacted]";
  }
}

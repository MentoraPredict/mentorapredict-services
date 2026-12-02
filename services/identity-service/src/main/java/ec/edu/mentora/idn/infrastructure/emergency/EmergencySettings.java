package ec.edu.mentora.idn.infrastructure.emergency;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings of the emergency accounts.
 *
 * @param secretsKeyFile file with a base64 key of 32 bytes that encrypts the second factors. Empty
 *     means the installation has no emergency accounts
 * @param bootstrapInstitution institution whose first emergency account the secret may create
 * @param bootstrapSecret random secret of at least 32 characters
 */
@ConfigurationProperties("mentora.emergency")
record EmergencySettings(
    @DefaultValue("") String secretsKeyFile,
    @DefaultValue("") String bootstrapInstitution,
    @DefaultValue("") String bootstrapSecret) {
  private static final int MIN_SECRET = 32;

  EmergencySettings {
    if (bootstrapInstitution.isBlank() != bootstrapSecret.isBlank()) {
      throw new IllegalStateException("Set both the bootstrap institution and secret, or neither");
    }
    if (!bootstrapSecret.isBlank() && bootstrapSecret.length() < MIN_SECRET) {
      throw new IllegalStateException("The bootstrap secret needs at least 32 characters");
    }
  }

  @Override
  public String toString() {
    return "EmergencySettings[redacted]";
  }
}

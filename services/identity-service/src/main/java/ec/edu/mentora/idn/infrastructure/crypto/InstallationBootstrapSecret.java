package ec.edu.mentora.idn.infrastructure.crypto;

import ec.edu.mentora.idn.application.port.out.emergency.BootstrapSecretPort;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;

/** The secret of the installation settings, valid for one institution. */
final class InstallationBootstrapSecret implements BootstrapSecretPort {
  private final EmergencySettings settings;

  InstallationBootstrapSecret(EmergencySettings settings) {
    this.settings = settings;
  }

  @Override
  public boolean matches(UUID institutionId, String secret) {
    return !settings.bootstrapSecret().isBlank()
        && settings.bootstrapInstitution().equalsIgnoreCase(institutionId.toString())
        && MessageDigest.isEqual(
            settings.bootstrapSecret().getBytes(StandardCharsets.UTF_8),
            secret.getBytes(StandardCharsets.UTF_8));
  }
}

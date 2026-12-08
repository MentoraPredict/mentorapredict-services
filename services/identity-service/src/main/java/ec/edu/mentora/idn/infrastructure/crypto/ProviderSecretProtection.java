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
}

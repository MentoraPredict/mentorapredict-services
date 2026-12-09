package ec.edu.mentora.idn.infrastructure.crypto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProviderSecretProtectionTest {
  @Test
  void protectsSecretsAndBindsThemToTheInstitution(@TempDir Path directory) throws Exception {
    Path key = directory.resolve("key");
    Files.writeString(key, Base64.getEncoder().encodeToString(new byte[32]));
    var protection = new ProviderSecretProtection(key.toString());
    UUID institution = UUID.randomUUID();

    String sealed = protection.protect(institution, "client-secret");
    assertNotEquals("client-secret", sealed);
    assertEquals("client-secret", protection.recover(institution, sealed));
    assertNotEquals(sealed, protection.protect(institution, "client-secret"));
    assertThrows(
        ServiceUnavailableException.class, () -> protection.recover(UUID.randomUUID(), sealed));
  }

  @Test
  void refusesToStoreSecretsWithoutAKey() {
    var protection = new ProviderSecretProtection("");
    UUID institution = UUID.randomUUID();
    assertThrows(
        ServiceUnavailableException.class, () -> protection.protect(institution, "client-secret"));
  }
}

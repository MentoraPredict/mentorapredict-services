package ec.edu.mentora.idn.infrastructure.crypto;

import ec.edu.mentora.idn.application.port.out.emergency.BootstrapSecretPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Wires the secret that creates the first emergency administrator. */
@Configuration(proxyBeanMethods = false)
class EmergencyBootstrapConfiguration {

  @Bean
  BootstrapSecretPort bootstrapSecret(EmergencySettings settings) {
    return new InstallationBootstrapSecret(settings);
  }

  /** The secret of the installation settings. */
  static final class InstallationBootstrapSecret implements BootstrapSecretPort {
    private final EmergencySettings settings;

    InstallationBootstrapSecret(EmergencySettings settings) {
      this.settings = settings;
    }

    @Override
    public boolean matches(String secret) {
      return !settings.bootstrapSecret().isBlank()
          && MessageDigest.isEqual(
              settings.bootstrapSecret().getBytes(StandardCharsets.UTF_8),
              secret.getBytes(StandardCharsets.UTF_8));
    }
  }
}

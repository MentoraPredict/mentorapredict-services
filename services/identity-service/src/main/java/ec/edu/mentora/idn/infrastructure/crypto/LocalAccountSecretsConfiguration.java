package ec.edu.mentora.idn.infrastructure.crypto;

import ec.edu.mentora.idn.application.port.out.account.PasswordBlocklistPort;
import ec.edu.mentora.idn.application.port.out.account.TemporaryPasswordPort;
import ec.edu.mentora.idn.application.port.out.session.RefreshTokenPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires what the credentials of the local accounts need. */
@Configuration(proxyBeanMethods = false)
class LocalAccountSecretsConfiguration {

  @Bean
  TemporaryPasswordPort temporaryPasswords() {
    return new RandomTemporaryPassword();
  }

  @Bean
  RefreshTokenPort refreshTokens() {
    return new Sha256RefreshTokens();
  }

  @Bean
  PasswordBlocklistPort passwordBlocklist() {
    return BundledPasswordBlocklist.load();
  }
}

package ec.edu.mentora.idn.infrastructure.crypto;

import ec.edu.mentora.idn.application.port.out.account.TemporaryPasswordPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires what the credentials of the local accounts need. */
@Configuration(proxyBeanMethods = false)
class LocalAccountSecretsConfiguration {

  @Bean
  TemporaryPasswordPort temporaryPasswords() {
    return new RandomTemporaryPassword();
  }
}

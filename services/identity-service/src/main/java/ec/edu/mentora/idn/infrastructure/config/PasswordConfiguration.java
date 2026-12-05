package ec.edu.mentora.idn.infrastructure.config;

import ec.edu.mentora.idn.application.account.ChosenPasswords;
import ec.edu.mentora.idn.application.account.PasswordCheck;
import ec.edu.mentora.idn.application.port.out.account.PasswordBlocklistPort;
import ec.edu.mentora.idn.application.port.out.emergency.PasswordHashPort;
import ec.edu.mentora.idn.infrastructure.persistence.SignInStores;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires how the passwords of the local accounts are checked and chosen. */
@Configuration(proxyBeanMethods = false)
class PasswordConfiguration {

  @Bean
  PasswordCheck passwordCheck(SignInStores stores, PasswordHashPort hashes) {
    return new PasswordCheck(stores.credentials(), hashes, Clock.systemUTC());
  }

  @Bean
  ChosenPasswords chosenPasswords(PasswordHashPort hashes, PasswordBlocklistPort compromised) {
    return new ChosenPasswords(hashes, compromised);
  }
}

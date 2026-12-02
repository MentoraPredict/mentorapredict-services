package ec.edu.mentora.idn.infrastructure;

import ec.edu.mentora.idn.application.CheckSession;
import ec.edu.mentora.idn.application.RevokeUserSessions;
import ec.edu.mentora.idn.application.port.in.CheckSessionUseCase;
import ec.edu.mentora.idn.application.port.in.RevokeUserSessionsUseCase;
import ec.edu.mentora.idn.application.port.out.SessionRevocationStore;
import ec.edu.mentora.idn.infrastructure.keycloak.KeycloakSessionLogout;
import ec.edu.mentora.idn.infrastructure.keycloak.KeycloakSettings;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the use cases that end sessions and reject the tokens of ended ones. */
@Configuration(proxyBeanMethods = false)
class SessionRevocationConfiguration {

  @Bean
  CheckSessionUseCase checkSessionUseCase(SessionRevocationStore store) {
    return new CheckSession(store);
  }

  @Bean
  RevokeUserSessionsUseCase revokeUserSessionsUseCase(
      SessionRevocationStore store, KeycloakSettings keycloak) {
    return new RevokeUserSessions(store, new KeycloakSessionLogout(keycloak), Clock.systemUTC());
  }
}

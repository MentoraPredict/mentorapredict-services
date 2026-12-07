package ec.edu.mentora.idn.infrastructure.config;

import ec.edu.mentora.idn.application.port.in.session.CheckSessionUseCase;
import ec.edu.mentora.idn.application.port.in.session.RevokeUserSessionsUseCase;
import ec.edu.mentora.idn.application.port.out.session.SessionRevocationStorePort;
import ec.edu.mentora.idn.application.session.CheckSession;
import ec.edu.mentora.idn.application.session.RevokeUserSessions;
import ec.edu.mentora.idn.infrastructure.keycloak.KeycloakSessionLogout;
import ec.edu.mentora.idn.infrastructure.keycloak.KeycloakSettings;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the use cases that end sessions and reject the tokens of ended ones. */
@Configuration(proxyBeanMethods = false)
class SessionRevocationConfiguration {

  @Bean
  CheckSessionUseCase checkSessionUseCase(SessionRevocationStorePort store) {
    return new CheckSession(store);
  }

  @Bean
  RevokeUserSessionsUseCase revokeUserSessionsUseCase(
      SessionRevocationStorePort store, KeycloakSettings keycloak) {
    return new RevokeUserSessions(store, new KeycloakSessionLogout(keycloak), Clock.systemUTC());
  }
}

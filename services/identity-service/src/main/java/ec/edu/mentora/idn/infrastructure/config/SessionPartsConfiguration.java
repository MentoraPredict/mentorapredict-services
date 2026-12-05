package ec.edu.mentora.idn.infrastructure.config;

import ec.edu.mentora.idn.application.access.LocalSignInMethod;
import ec.edu.mentora.idn.application.port.in.access.ReadAccessProvidersUseCase;
import ec.edu.mentora.idn.application.port.out.role.UserRoleStorePort;
import ec.edu.mentora.idn.application.port.out.session.RefreshTokenPort;
import ec.edu.mentora.idn.application.port.out.token.AccessTokenIssuerPort;
import ec.edu.mentora.idn.application.session.SessionEnding;
import ec.edu.mentora.idn.application.session.SessionIssuer;
import ec.edu.mentora.idn.application.session.SessionTokens;
import ec.edu.mentora.idn.application.session.SignInAudit;
import ec.edu.mentora.idn.infrastructure.persistence.SignInStores;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires what sign-in, renewal and change of password share. */
@Configuration(proxyBeanMethods = false)
// The wiring names each part and each of its ports.
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
class SessionPartsConfiguration {

  @Bean
  LocalSignInMethod localSignInMethod(ReadAccessProvidersUseCase providers) {
    return new LocalSignInMethod(providers);
  }

  @Bean
  SignInAudit signInAudit(SignInStores stores) {
    return new SignInAudit(stores.records());
  }

  @Bean
  SessionTokens sessionTokens(
      SignInStores stores, RefreshTokenPort refreshTokens, AccessTokenIssuerPort accessTokens) {
    return new SessionTokens(stores.sessions(), refreshTokens, accessTokens);
  }

  @Bean
  SessionIssuer sessionIssuer(UserRoleStorePort roles, SessionTokens tokens) {
    return new SessionIssuer(roles, tokens, Clock.systemUTC());
  }

  @Bean
  SessionEnding sessionEnding(SignInStores stores, SignInAudit audit) {
    return new SessionEnding(stores.sessions(), audit, Clock.systemUTC());
  }
}

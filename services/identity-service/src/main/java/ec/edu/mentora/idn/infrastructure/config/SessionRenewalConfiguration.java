package ec.edu.mentora.idn.infrastructure.config;

import ec.edu.mentora.idn.application.access.LocalSignInMethod;
import ec.edu.mentora.idn.application.port.in.session.CloseSessionUseCase;
import ec.edu.mentora.idn.application.port.in.session.RenewSessionUseCase;
import ec.edu.mentora.idn.application.port.out.session.RefreshTokenPort;
import ec.edu.mentora.idn.application.session.CloseSession;
import ec.edu.mentora.idn.application.session.RenewSession;
import ec.edu.mentora.idn.application.session.SessionEnding;
import ec.edu.mentora.idn.application.session.SessionIssuer;
import ec.edu.mentora.idn.application.session.SessionRenewal;
import ec.edu.mentora.idn.infrastructure.persistence.SignInStores;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the renewal and the closing of sessions. */
@Configuration(proxyBeanMethods = false)
// The wiring names each use case and its parts.
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
class SessionRenewalConfiguration {

  @Bean
  SessionRenewal sessionRenewal(
      LocalSignInMethod method, SessionIssuer sessions, SessionEnding ending) {
    return new SessionRenewal(method, sessions, ending, Clock.systemUTC());
  }

  @Bean
  RenewSessionUseCase renewSessionUseCase(
      SignInStores stores, RefreshTokenPort tokens, SessionRenewal renewal) {
    return new RenewSession(stores.sessions(), tokens, renewal);
  }

  @Bean
  CloseSessionUseCase closeSessionUseCase(
      SignInStores stores, RefreshTokenPort tokens, SessionEnding ending) {
    return new CloseSession(stores.sessions(), tokens, ending);
  }
}

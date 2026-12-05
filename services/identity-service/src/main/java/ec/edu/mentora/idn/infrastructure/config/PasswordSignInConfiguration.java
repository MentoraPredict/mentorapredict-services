package ec.edu.mentora.idn.infrastructure.config;

import ec.edu.mentora.idn.application.access.LocalSignInMethod;
import ec.edu.mentora.idn.application.account.ChosenPasswords;
import ec.edu.mentora.idn.application.account.PasswordCheck;
import ec.edu.mentora.idn.application.port.in.session.SignInWithPasswordUseCase;
import ec.edu.mentora.idn.application.session.PasswordSignInAttempt;
import ec.edu.mentora.idn.application.session.SessionIssuer;
import ec.edu.mentora.idn.application.session.SignInAudit;
import ec.edu.mentora.idn.application.session.SignInGate;
import ec.edu.mentora.idn.application.session.SignInJournal;
import ec.edu.mentora.idn.application.session.SignInWithPassword;
import ec.edu.mentora.idn.application.session.VerifiedSignIn;
import ec.edu.mentora.idn.infrastructure.persistence.SignInStores;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the sign-in with user name and password. */
@Configuration(proxyBeanMethods = false)
// The wiring names each part of the sign-in.
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
class PasswordSignInConfiguration {

  @Bean
  SignInGate signInGate(
      LocalSignInMethod method,
      SignInStores stores,
      @Value("${mentora.sign-in.failures-per-address:100}") int failuresPerAddress) {
    return new SignInGate(method, stores.records(), failuresPerAddress, Clock.systemUTC());
  }

  @Bean
  VerifiedSignIn verifiedSignIn(
      SignInStores stores, ChosenPasswords passwords, SessionIssuer sessions, SignInAudit audit) {
    return new VerifiedSignIn(passwords, sessions, new SignInJournal(stores.credentials(), audit));
  }

  @Bean
  SignInWithPasswordUseCase signInWithPasswordUseCase(
      SignInStores stores, SignInGate gate, PasswordSignInAttempt attempt) {
    return new SignInWithPassword(stores.credentials(), gate, attempt);
  }

  @Bean
  PasswordSignInAttempt passwordSignInAttempt(
      SignInStores stores, PasswordCheck check, VerifiedSignIn verified, SignInAudit audit) {
    return new PasswordSignInAttempt(stores.credentials(), check, verified, audit);
  }
}

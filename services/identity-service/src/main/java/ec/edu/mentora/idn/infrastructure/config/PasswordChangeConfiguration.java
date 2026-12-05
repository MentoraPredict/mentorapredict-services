package ec.edu.mentora.idn.infrastructure.config;

import ec.edu.mentora.idn.application.account.ChosenPasswords;
import ec.edu.mentora.idn.application.account.PasswordCheck;
import ec.edu.mentora.idn.application.port.in.account.ChangePasswordUseCase;
import ec.edu.mentora.idn.application.session.ChangePassword;
import ec.edu.mentora.idn.application.session.PasswordChangeAttempt;
import ec.edu.mentora.idn.application.session.PasswordReplacement;
import ec.edu.mentora.idn.application.session.SessionEnding;
import ec.edu.mentora.idn.application.session.SignInAudit;
import ec.edu.mentora.idn.infrastructure.persistence.SignInStores;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the change of password. */
@Configuration(proxyBeanMethods = false)
// The wiring names each part of the change.
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
class PasswordChangeConfiguration {

  @Bean
  PasswordReplacement passwordReplacement(
      SignInStores stores, SessionEnding sessions, SignInAudit audit) {
    return new PasswordReplacement(stores.credentials(), sessions, audit);
  }

  @Bean
  ChangePasswordUseCase changePasswordUseCase(
      SignInStores stores,
      PasswordCheck check,
      ChosenPasswords passwords,
      PasswordReplacement replacement) {
    return new ChangePassword(
        stores.credentials(), new PasswordChangeAttempt(check, passwords, replacement));
  }
}

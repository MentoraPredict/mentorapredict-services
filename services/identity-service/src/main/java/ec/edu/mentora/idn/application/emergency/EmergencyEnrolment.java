package ec.edu.mentora.idn.application.emergency;

import ec.edu.mentora.idn.application.port.out.emergency.BootstrapSecretPort;
import ec.edu.mentora.idn.application.port.out.emergency.EmergencyAccountStorePort;
import ec.edu.mentora.idn.application.port.out.emergency.PasswordHashPort;
import ec.edu.mentora.idn.application.port.out.emergency.SecondFactorPort;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.EmergencyFactors;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.EmergencyUse;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.EmergencyUsername;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.SecondFactorEnrollment;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;

/** Gives an account its password and a new second factor. It stays inactive until confirmed. */
@UseCase
public final class EmergencyEnrolment {
  private final EmergencyAccountStorePort store;
  private final PasswordHashPort passwords;
  private final SecondFactorPort codes;
  private final BootstrapSecretPort bootstrap;

  public EmergencyEnrolment(
      EmergencyAccountStorePort store,
      PasswordHashPort passwords,
      SecondFactorPort codes,
      BootstrapSecretPort bootstrap) {
    this.store = store;
    this.passwords = passwords;
    this.codes = codes;
    this.bootstrap = bootstrap;
  }

  /** Whether no emergency account is active yet and the installation secret is the right one. */
  boolean mayStart(UUID institutionId, String activationSecret) {
    return !store.hasActive(institutionId) && bootstrap.matches(activationSecret);
  }

  SecondFactorEnrollment enrol(UUID institutionId, EmergencyUsername username, char[] password) {
    UUID id =
        store.find(institutionId, username).map(EmergencyAccount::id).orElseGet(UUID::randomUUID);
    SecondFactorEnrollment factor = codes.enrol(id, username.value());
    EmergencyFactors factors = new EmergencyFactors(passwords.hash(password), factor.sealed(), 0);
    store.save(institutionId, EmergencyAccount.enrolling(id, username, factors));
    store.record(
        institutionId, EmergencyUse.enrolment(username, id, EmergencyUse.Outcome.ACCEPTED));
    return factor;
  }

  void refuse(UUID institutionId, EmergencyUsername username) {
    store.record(
        institutionId, EmergencyUse.enrolment(username, null, EmergencyUse.Outcome.REFUSED));
  }
}

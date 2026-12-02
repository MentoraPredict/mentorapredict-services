package ec.edu.mentora.idn.application;

import ec.edu.mentora.idn.application.port.out.EmergencyAccountStore;
import ec.edu.mentora.idn.application.port.out.PasswordHashPort;
import ec.edu.mentora.idn.application.port.out.SecondFactorEnrollment;
import ec.edu.mentora.idn.application.port.out.SecondFactorPort;
import ec.edu.mentora.idn.domain.EmergencyAccount;
import ec.edu.mentora.idn.domain.EmergencyFactors;
import ec.edu.mentora.idn.domain.EmergencyUse;
import ec.edu.mentora.idn.domain.EmergencyUsername;
import java.util.UUID;

/** Gives an account its password and a new second factor. It stays inactive until confirmed. */
public final class EmergencyEnrolment {
  private final EmergencyAccountStore store;
  private final PasswordHashPort passwords;
  private final SecondFactorPort codes;

  public EmergencyEnrolment(
      EmergencyAccountStore store, PasswordHashPort passwords, SecondFactorPort codes) {
    this.store = store;
    this.passwords = passwords;
    this.codes = codes;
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

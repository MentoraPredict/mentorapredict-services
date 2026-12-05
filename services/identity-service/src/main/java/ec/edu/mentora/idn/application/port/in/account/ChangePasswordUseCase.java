package ec.edu.mentora.idn.application.port.in.account;

import java.util.UUID;

/** Changes the password of the local account of somebody who is signed in. */
public interface ChangePasswordUseCase {

  /** The other sessions of the user end; the one that asks stays. */
  Status execute(UUID institutionId, PasswordChange change);

  /** What happened. */
  enum Status {
    CHANGED,
    /** The current password was wrong, the account is locked or the user has no local account. */
    REJECTED,
    /** The new password does not meet the rules or is a compromised one. */
    PASSWORD_NOT_ACCEPTABLE,
    UNAVAILABLE
  }
}

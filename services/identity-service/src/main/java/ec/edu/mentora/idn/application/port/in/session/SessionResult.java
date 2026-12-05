package ec.edu.mentora.idn.application.port.in.session;

import org.jspecify.annotations.Nullable;

/** Outcome of opening or renewing a session. Only a success carries one. */
public record SessionResult(Status status, @Nullable IssuedSession session) {

  public static SessionResult of(Status status) {
    return new SessionResult(status, null);
  }

  public static SessionResult rejected() {
    return of(Status.REJECTED);
  }

  public static SessionResult passwordChangeRequired() {
    return of(Status.PASSWORD_CHANGE_REQUIRED);
  }

  public static SessionResult passwordNotAcceptable() {
    return of(Status.PASSWORD_NOT_ACCEPTABLE);
  }

  public static SessionResult opened(IssuedSession session) {
    return new SessionResult(Status.OPENED, session);
  }

  /** What happened. */
  public enum Status {
    OPENED,
    /** No reason is given: it would tell whether an account exists or is locked. */
    REJECTED,
    /** The password was right but temporary: it has to come with a new one. */
    PASSWORD_CHANGE_REQUIRED,
    /** The new password does not meet the rules or is a compromised one. */
    PASSWORD_NOT_ACCEPTABLE,
    /** Too many refused attempts came from the same address. */
    TOO_MANY_ATTEMPTS,
    UNAVAILABLE
  }
}

package ec.edu.mentora.authz.domain.decision;

/** Why a request is refused, and how the gateway answers it. */
public enum Reason {
  NO_BEARER_TOKEN(Status.UNAUTHORIZED),
  MALFORMED_TOKEN(Status.UNAUTHORIZED),
  UNTRUSTED_TOKEN(Status.UNAUTHORIZED),
  INVALID_CLAIMS(Status.UNAUTHORIZED),
  OUTSIDE_VALIDITY(Status.UNAUTHORIZED),
  REVOKED(Status.UNAUTHORIZED),
  OTHER_INSTITUTION(Status.FORBIDDEN),
  INSTITUTION_NOT_ACTIVE(Status.FORBIDDEN),
  KEYS_UNAVAILABLE(Status.UNAVAILABLE),
  STATE_UNAVAILABLE(Status.UNAVAILABLE),
  NOT_CONFIGURED(Status.UNAVAILABLE);

  /** The answers of the contract: 401, 403 and 503. */
  public enum Status {
    UNAUTHORIZED,
    FORBIDDEN,
    UNAVAILABLE
  }

  private final Status status;

  Reason(Status status) {
    this.status = status;
  }

  public Status status() {
    return status;
  }
}

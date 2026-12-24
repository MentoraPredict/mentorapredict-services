package ec.edu.mentora.platform.authorization;

/** Why a token is refused, and the status that answers it. */
enum TokenRefusal {
  INVALID_CLAIMS(401),
  OUTSIDE_VALIDITY(401),
  REVOKED(401),
  OTHER_INSTITUTION(403),
  INSTITUTION_NOT_ACTIVE(403),
  KEYS_UNAVAILABLE(503),
  STATE_UNAVAILABLE(503);

  private final int status;

  TokenRefusal(int status) {
    this.status = status;
  }

  int status() {
    return status;
  }
}

package ec.edu.mentora.platform.authorization;

/** A token that a check refuses. It carries no token and no personal data. */
final class RefusedTokenException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  private final TokenRefusal refusal;

  RefusedTokenException(TokenRefusal refusal) {
    super(refusal.name(), null, false, false);
    this.refusal = refusal;
  }

  TokenRefusal refusal() {
    return refusal;
  }
}

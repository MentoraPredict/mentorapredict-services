package ec.edu.mentora.idn.domain.account;

import java.util.Objects;
import java.util.UUID;

/**
 * The account identity-service keeps for a user of an institution. A temporary password is one the
 * system gave and the person has not replaced yet.
 */
public record LocalAccount(UUID userId, String username, boolean temporaryPassword) {
  public LocalAccount {
    Objects.requireNonNull(userId, "userId");
    Objects.requireNonNull(username, "username");
  }
}

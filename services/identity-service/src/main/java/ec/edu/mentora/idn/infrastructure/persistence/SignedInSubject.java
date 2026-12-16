package ec.edu.mentora.idn.infrastructure.persistence;

import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** Who is making the request, for the statements that record the author of a change. */
final class SignedInSubject {

  private SignedInSubject() {}

  /** The subject of the token of the request, when somebody is signed in. */
  static @Nullable UUID current() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null || !authentication.isAuthenticated()) {
      return null;
    }
    try {
      return UUID.fromString(authentication.getName());
    } catch (IllegalArgumentException notAUser) {
      return null;
    }
  }
}

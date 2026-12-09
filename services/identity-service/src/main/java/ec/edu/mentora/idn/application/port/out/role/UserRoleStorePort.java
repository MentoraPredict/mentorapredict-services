package ec.edu.mentora.idn.application.port.out.role;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The roles each user holds in an institution. Every method may fail with {@link
 * ServiceUnavailableException} when the storage cannot answer.
 */
public interface UserRoleStorePort {
  /** The roles of the user, or empty when the institution has no such user. */
  Optional<Set<String>> find(UUID institutionId, UUID userId);

  /** Gives the role to the user; giving it again changes nothing. */
  void give(UUID institutionId, UUID userId, String role);

  /** Takes the role from the user; taking a role the user lacks changes nothing. */
  void take(UUID institutionId, UUID userId, String role);
}

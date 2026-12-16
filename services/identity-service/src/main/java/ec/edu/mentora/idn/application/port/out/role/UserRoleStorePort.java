package ec.edu.mentora.idn.application.port.out.role;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.role.DirectPermission;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The roles each user holds in an institution, and the permissions given or denied to them apart
 * from those. Every method may fail with {@link ServiceUnavailableException} when the storage
 * cannot answer.
 */
public interface UserRoleStorePort {
  /** The roles of the user, or empty when the institution has no such user. */
  Optional<Set<String>> find(UUID institutionId, UUID userId);

  /** Gives the role to the user; giving it again changes nothing. */
  void give(UUID institutionId, UUID userId, String role);

  /** Takes the role from the user; taking a role the user lacks changes nothing. */
  void take(UUID institutionId, UUID userId, String role);

  /** The direct permissions of the user, or empty when the institution has no such user. */
  Optional<List<DirectPermission>> findDirect(UUID institutionId, UUID userId);

  /**
   * Keeps it only while the user still holds {@code replaced} with the same effect and permission
   * (null: none), so what was decided from that value still holds. Answers whether it was kept.
   */
  boolean keepDirect(
      UUID institutionId,
      UUID userId,
      DirectPermission permission,
      @Nullable DirectPermission replaced);

  /** Removes it; removing what the user lacks changes nothing. */
  void dropDirect(
      UUID institutionId, UUID userId, DirectPermission.Effect effect, String permission);
}

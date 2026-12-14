package ec.edu.mentora.platform.permission;

import java.util.Set;
import java.util.UUID;

/**
 * The effective permissions of the user of the current request, as identity-service computes them.
 *
 * <p>Every question is answered for that user and nobody else. Without an authenticated user, or
 * when the permissions cannot be known, nothing is allowed.
 */
public interface PermissionEvaluator {

  /** True when the current user holds the permission, with any scope. */
  boolean allows(String permission);

  /**
   * The scope letters with which the current user holds the permission; empty when it is not
   * allowed. The service turns each letter into records with its own data.
   */
  Set<String> scopesOf(String permission);

  /**
   * True when something of the permission is denied to the current user, or when that cannot be
   * known. For a service whose routes a role opens and only a denial closes; for one that reaches
   * records by scope, {@link #scopesOf} already leaves out what is denied.
   */
  boolean denies(String permission);

  /** Forgets what is remembered of one user, so the next question asks identity-service again. */
  void evict(UUID tenantId, UUID userId);

  /** Forgets what is remembered of every user. */
  void evictAll();

  /** Same as {@link #allows}, for Spring Security expressions: {@code @permissions.has('...')}. */
  default boolean has(String permission) {
    return allows(permission);
  }
}

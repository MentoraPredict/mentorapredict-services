package ec.edu.mentora.platform.permission;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Permissions that a test decides, for the current user whoever it is. It starts with none, so
 * whatever the test does not grant is denied.
 */
public final class FakePermissionEvaluator implements PermissionEvaluator {

  private final Map<String, Set<String>> grants = new ConcurrentHashMap<>();

  /** Grants the permission with these scopes, replacing the ones it had. */
  public FakePermissionEvaluator grant(String permission, String... scopes) {
    if (scopes.length == 0) {
      throw new IllegalArgumentException("A grant needs at least one scope");
    }
    grants.put(permission, Set.of(scopes));
    return this;
  }

  /** Takes the permission away. */
  public FakePermissionEvaluator revoke(String permission) {
    grants.remove(permission);
    return this;
  }

  @Override
  public boolean allows(String permission) {
    return grants.containsKey(permission);
  }

  @Override
  public Set<String> scopesOf(String permission) {
    return grants.getOrDefault(permission, Set.of());
  }

  /** Nothing is remembered, so there is nothing to forget. */
  @Override
  public void evict(UUID tenantId, UUID userId) {}

  /** Nothing is remembered, so there is nothing to forget. */
  @Override
  public void evictAll() {}
}

package ec.edu.mentora.platform.tenant;

import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Runs one unit of work with the tenant of the authenticated actor.
 *
 * <p>The previous value is restored afterwards, so a nested call or a pooled thread never keeps the
 * institution of another request. Repositories read the value through {@link TenantContext}.
 */
public final class TenantScope {

  private TenantScope() {}

  public static <T> T enTenant(UUID tenantId, Supplier<T> trabajo) {
    UUID requerido = Objects.requireNonNull(tenantId, "A tenant is required");
    UUID anterior = TenantContext.current().orElse(null);
    TenantContext.set(requerido);
    try {
      return trabajo.get();
    } finally {
      if (anterior == null) {
        TenantContext.clear();
      } else {
        TenantContext.set(anterior);
      }
    }
  }
}

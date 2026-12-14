package ec.edu.mentora.classroom.application;

import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Runs one use case with the tenant of the authenticated actor.
 *
 * <p>Every repository reads {@code app.tenant_id}; the previous value is restored afterwards so a
 * nested call or a pooled thread never leaks the institution of another request.
 */
public final class ContextoSolicitud {

  private ContextoSolicitud() {}

  public static <T> T enTenant(UUID tenantId, Supplier<T> trabajo) {
    UUID anterior = TenantContext.current().orElse(null);
    TenantContext.set(tenantId);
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

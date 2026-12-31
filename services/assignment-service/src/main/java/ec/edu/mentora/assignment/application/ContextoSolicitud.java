package ec.edu.mentora.assignment.application;

import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Runs one use case with the tenant of the authenticated actor and restores the previous value
 * afterwards, so a pooled thread or nested call never leaks another institution.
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

  public static void ejecutarEnTenant(UUID tenantId, Runnable trabajo) {
    enTenant(
        tenantId,
        () -> {
          trabajo.run();
          return null;
        });
  }
}

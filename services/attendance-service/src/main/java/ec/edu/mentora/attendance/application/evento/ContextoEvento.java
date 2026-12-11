package ec.edu.mentora.attendance.application.evento;

import ec.edu.mentora.platform.correlation.CorrelationContext;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/** Runs the projection of one event with the tenant and correlation of its envelope. */
public final class ContextoEvento {

  private ContextoEvento() {}

  public static <T> T ejecutar(EventoCabecera cabecera, Supplier<T> accion) {
    UUID tenantPrevio = TenantContext.current().orElse(null);
    String correlacionPrevia = CorrelationContext.current().orElse(null);
    TenantContext.set(cabecera.tenantId());
    CorrelationContext.set(cabecera.correlationId());
    try {
      return accion.get();
    } finally {
      restaurar(tenantPrevio, correlacionPrevia);
    }
  }

  private static void restaurar(@Nullable UUID tenantPrevio, @Nullable String correlacionPrevia) {
    if (tenantPrevio == null) {
      TenantContext.clear();
    } else {
      TenantContext.set(tenantPrevio);
    }
    if (correlacionPrevia == null) {
      CorrelationContext.clear();
    } else {
      CorrelationContext.set(correlacionPrevia);
    }
  }
}

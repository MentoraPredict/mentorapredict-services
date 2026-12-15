package ec.edu.mentora.peo;

import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.springframework.dao.DataIntegrityViolationException;

/** Runs two independent transactions with the same authenticated tenant. */
final class CompetenciaRestriccionPrueba {
  private CompetenciaRestriccionPrueba() {}

  static List<Boolean> ejecutar(UUID tenant, Runnable primero, Runnable segundo) throws Exception {
    var listos = new CountDownLatch(2);
    var inicio = new CountDownLatch(1);
    try (var ejecutor = Executors.newFixedThreadPool(2)) {
      var a = ejecutor.submit(() -> intentar(tenant, primero, listos, inicio));
      var b = ejecutor.submit(() -> intentar(tenant, segundo, listos, inicio));
      try {
        if (!listos.await(10, TimeUnit.SECONDS)) {
          throw new IllegalStateException("Los trabajadores no iniciaron");
        }
      } finally {
        inicio.countDown();
      }
      return List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS));
    }
  }

  private static boolean intentar(
      UUID tenant, Runnable trabajo, CountDownLatch listos, CountDownLatch inicio)
      throws InterruptedException {
    TenantContext.set(tenant);
    try {
      listos.countDown();
      inicio.await();
      trabajo.run();
      return true;
    } catch (DataIntegrityViolationException conflicto) {
      return false;
    } finally {
      TenantContext.clear();
    }
  }
}

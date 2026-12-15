package ec.edu.mentora.aca.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import ec.edu.mentora.platform.tenant.TenantContext;
import io.grpc.Context;
import io.grpc.stub.StreamObserver;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class TenantScopeGrpcTest {
  @Test
  void restauraContextoTrasExitoYErrorAlReutilizarHilo() throws Exception {
    var servicio = new RespuestaAcademicaGrpc(mock(CursoresAcademicosGrpc.class)) {};
    var ejecutor = Executors.newSingleThreadExecutor();
    UUID anterior = UUID.randomUUID();
    UUID primero = UUID.randomUUID();
    UUID segundo = UUID.randomUUID();
    try {
      ejecutor
          .submit(
              () -> {
                TenantContext.set(anterior);
                ejecutar(servicio, primero, false);
                assertThat(TenantContext.require()).isEqualTo(anterior);
                ejecutar(servicio, segundo, true);
                assertThat(TenantContext.require()).isEqualTo(anterior);
                TenantContext.clear();
              })
          .get(5, TimeUnit.SECONDS);
      assertThat(ejecutor.submit(() -> TenantContext.current().isEmpty()).get(5, TimeUnit.SECONDS))
          .isTrue();
    } finally {
      ejecutor.shutdownNow();
      assertThat(ejecutor.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
    }
  }

  private static void ejecutar(RespuestaAcademicaGrpc servicio, UUID tenant, boolean fallar) {
    Context.current()
        .withValue(InterceptorAcademicoGrpc.TENANT, tenant)
        .run(
            () ->
                servicio.responder(
                    new Observador(),
                    () -> {
                      assertThat(TenantContext.require()).isEqualTo(tenant);
                      if (fallar) {
                        throw new IllegalStateException("error de prueba");
                      }
                      return "ok";
                    }));
  }

  private static final class Observador implements StreamObserver<String> {
    @Override
    public void onNext(String valor) {}

    @Override
    public void onError(Throwable error) {}

    @Override
    public void onCompleted() {}
  }
}

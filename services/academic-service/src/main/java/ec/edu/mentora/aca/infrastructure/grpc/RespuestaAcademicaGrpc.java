package ec.edu.mentora.aca.infrastructure.grpc;

import ec.edu.mentora.aca.application.port.in.PaginaAcademica;
import ec.edu.mentora.aca.application.port.in.SolicitudPagina;
import ec.edu.mentora.contracts.academic.v1.AcademicServiceGrpc;
import ec.edu.mentora.platform.tenant.TenantScope;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

abstract class RespuestaAcademicaGrpc extends AcademicServiceGrpc.AcademicServiceImplBase {
  private final CursoresAcademicosGrpc cursores;

  RespuestaAcademicaGrpc(CursoresAcademicosGrpc cursores) {
    this.cursores = cursores;
  }

  final <T> void responder(StreamObserver<T> observador, Supplier<T> operacion) {
    UUID tenant = InterceptorAcademicoGrpc.TENANT.get();
    if (tenant == null) {
      observador.onError(Status.UNAUTHENTICATED.asRuntimeException());
      return;
    }
    try {
      T valor = TenantScope.enTenant(tenant, operacion);
      observador.onNext(valor);
      observador.onCompleted();
    } catch (RuntimeException error) {
      observador.onError(CodigosAcademicosGrpc.traducir(error));
    }
  }

  final SolicitudPagina pagina(int tamano, String token, String consulta, Optional<UUID> filtro) {
    UUID tenant = java.util.Objects.requireNonNull(InterceptorAcademicoGrpc.TENANT.get());
    Optional<UUID> cursor =
        token.isEmpty()
            ? Optional.empty()
            : Optional.of(cursores.verificar(token, tenant, consulta, filtro));
    return new SolicitudPagina(tamano, cursor);
  }

  final String siguiente(PaginaAcademica<?> pagina, String consulta, Optional<UUID> filtro) {
    UUID tenant = java.util.Objects.requireNonNull(InterceptorAcademicoGrpc.TENANT.get());
    return pagina.siguiente().map(id -> emitir(tenant, consulta, filtro, id)).orElse("");
  }

  private String emitir(UUID tenant, String consulta, Optional<UUID> filtro, UUID id) {
    String token = java.util.Objects.requireNonNull(cursores.emitir(tenant, consulta, filtro, id));
    if (token.isEmpty()) {
      throw new IllegalStateException("Cursor provider returned an empty token");
    }
    return token;
  }
}

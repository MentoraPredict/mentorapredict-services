package ec.edu.mentora.aca.infrastructure.grpc;

import io.grpc.Context;
import io.grpc.Contexts;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.util.Objects;
import java.util.UUID;

/** Establishes the trusted tenant only after platform authentication and authorization. */
final class InterceptorAcademicoGrpc implements ServerInterceptor {
  static final Context.Key<UUID> TENANT = Context.key("aca-tenant");
  private final SeguridadAcademicaGrpc seguridad;

  InterceptorAcademicoGrpc(SeguridadAcademicaGrpc seguridad) {
    this.seguridad = seguridad;
  }

  @Override
  public <Q, R> ServerCall.Listener<Q> interceptCall(
      ServerCall<Q, R> call, Metadata metadata, ServerCallHandler<Q, R> next) {
    try {
      UUID tenant =
          Objects.requireNonNull(
              seguridad.autenticarYAutorizar(
                  call.getMethodDescriptor().getFullMethodName(), metadata));
      return Contexts.interceptCall(
          Context.current().withValue(TENANT, tenant), call, metadata, next);
    } catch (StatusRuntimeException ex) {
      Status.Code code = ex.getStatus().getCode();
      call.close(
          code == Status.Code.PERMISSION_DENIED ? Status.PERMISSION_DENIED : Status.UNAUTHENTICATED,
          new Metadata());
    } catch (RuntimeException ex) {
      call.close(Status.UNAUTHENTICATED, new Metadata());
    }
    return new ServerCall.Listener<>() {};
  }
}

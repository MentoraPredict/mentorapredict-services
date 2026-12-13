package ec.edu.mentora.attendance.infrastructure.grpc;

import ec.edu.mentora.attendance.application.ConflictoAsistenciaException;
import ec.edu.mentora.attendance.application.ConflictoVersionException;
import ec.edu.mentora.attendance.application.RecursoNoEncontradoException;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.time.format.DateTimeParseException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;

/** Translates domain failures into stable gRPC statuses of the internal contract. */
final class CodigosGrpc {

  private CodigosGrpc() {}

  static StatusRuntimeException aEstado(RuntimeException exception) {
    if (exception instanceof RecursoNoEncontradoException) {
      return Status.NOT_FOUND
          .withDescription(exception.getMessage())
          .withCause(exception)
          .asRuntimeException();
    }
    if (exception instanceof ConflictoVersionException) {
      return Status.FAILED_PRECONDITION
          .withDescription(exception.getMessage())
          .withCause(exception)
          .asRuntimeException();
    }
    if (exception instanceof ConflictoAsistenciaException) {
      return Status.ABORTED
          .withDescription(exception.getMessage())
          .withCause(exception)
          .asRuntimeException();
    }
    if (exception instanceof AccessDeniedException || exception instanceof SecurityException) {
      return Status.PERMISSION_DENIED
          .withDescription("The actor cannot perform this attendance operation")
          .withCause(exception)
          .asRuntimeException();
    }
    if (exception instanceof AuthenticationException) {
      return Status.UNAUTHENTICATED.withDescription(exception.getMessage()).asRuntimeException();
    }
    if (exception instanceof IllegalArgumentException
        || exception instanceof DateTimeParseException) {
      return Status.INVALID_ARGUMENT.withDescription(exception.getMessage()).asRuntimeException();
    }
    return Status.INTERNAL
        .withDescription("Unexpected attendance failure")
        .withCause(exception)
        .asRuntimeException();
  }
}

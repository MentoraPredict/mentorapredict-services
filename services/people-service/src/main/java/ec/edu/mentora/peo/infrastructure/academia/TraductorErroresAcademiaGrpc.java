package ec.edu.mentora.peo.infrastructure.academia;

import ec.edu.mentora.peo.application.port.out.AcademiaException;
import ec.edu.mentora.peo.application.port.out.AcademiaException.Reason;
import io.grpc.StatusRuntimeException;

final class TraductorErroresAcademiaGrpc {
  private TraductorErroresAcademiaGrpc() {}

  static AcademiaException from(StatusRuntimeException failure) {
    Reason reason =
        switch (failure.getStatus().getCode()) {
          case INVALID_ARGUMENT, OUT_OF_RANGE -> Reason.INVALID_INPUT;
          case UNAUTHENTICATED -> Reason.UNAUTHENTICATED;
          case PERMISSION_DENIED -> Reason.FORBIDDEN;
          case NOT_FOUND -> Reason.NOT_FOUND;
          case ALREADY_EXISTS, FAILED_PRECONDITION, ABORTED -> Reason.CONFLICT;
          case UNAVAILABLE -> Reason.UNAVAILABLE;
          case DEADLINE_EXCEEDED -> Reason.DEADLINE;
          default -> Reason.INTERNAL;
        };
    return new AcademiaException(reason);
  }
}

package ec.edu.mentora.attendance.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.attendance.application.ConflictoAsistenciaException;
import ec.edu.mentora.attendance.application.ConflictoVersionException;
import ec.edu.mentora.attendance.application.RecursoNoEncontradoException;
import io.grpc.Status;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class CodigosGrpcTest {

  @Test
  void aMissingRowBecomesNotFound() {
    assertThat(estado(new RecursoNoEncontradoException("missing")))
        .isEqualTo(Status.Code.NOT_FOUND);
  }

  @Test
  void aStaleVersionBecomesAborted() {
    assertThat(estado(new ConflictoAsistenciaException("stale"))).isEqualTo(Status.Code.ABORTED);
  }

  @Test
  void aConflictingIfMatchVersionBecomesFailedPrecondition() {
    assertThat(estado(new ConflictoVersionException("stale version")))
        .isEqualTo(Status.Code.FAILED_PRECONDITION);
  }

  @Test
  void aDeniedRelationshipBecomesPermissionDenied() {
    assertThat(estado(new AccessDeniedException("denied")))
        .isEqualTo(Status.Code.PERMISSION_DENIED);
  }

  @Test
  void anInvalidRequestBecomesInvalidArgument() {
    assertThat(estado(new IllegalArgumentException("invalid")))
        .isEqualTo(Status.Code.INVALID_ARGUMENT);
  }

  @Test
  void anUnexpectedFailureBecomesInternal() {
    assertThat(estado(new IllegalStateException("boom"))).isEqualTo(Status.Code.INTERNAL);
  }

  private static Status.Code estado(RuntimeException exception) {
    return CodigosGrpc.aEstado(exception).getStatus().getCode();
  }
}

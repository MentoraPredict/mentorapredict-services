package ec.edu.mentora.attendance.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.attendance.domain.Justification;
import ec.edu.mentora.contracts.attendance.v1.JustificationState;
import org.junit.jupiter.api.Test;

class MapeadorGrpcTest {

  @Test
  void theProtoJustificationStatesMapBackToTheDomain() {
    assertThat(MapeadorGrpc.aDominio(JustificationState.JUSTIFICATION_STATE_REQUESTED))
        .isEqualTo(Justification.Status.REQUESTED);
    assertThat(MapeadorGrpc.aDominio(JustificationState.JUSTIFICATION_STATE_APPROVED))
        .isEqualTo(Justification.Status.APPROVED);
    assertThat(MapeadorGrpc.aDominio(JustificationState.JUSTIFICATION_STATE_REJECTED))
        .isEqualTo(Justification.Status.REJECTED);
  }
}

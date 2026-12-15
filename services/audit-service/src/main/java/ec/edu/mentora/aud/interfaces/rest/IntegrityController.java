package ec.edu.mentora.aud.interfaces.rest;

import ec.edu.mentora.aud.application.port.in.IntegrityUseCase;
import ec.edu.mentora.aud.interfaces.rest.api.IntegrityApi;
import ec.edu.mentora.aud.interfaces.rest.model.IntegrityCheckpointPage;
import ec.edu.mentora.aud.interfaces.rest.model.IntegrityVerification;
import ec.edu.mentora.aud.interfaces.rest.model.IntegrityVerificationRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** The signed checkpoints and the verification of the chain. */
@RestController
class IntegrityController implements IntegrityApi {
  private final IntegrityUseCase integrity;

  IntegrityController(IntegrityUseCase integrity) {
    this.integrity = integrity;
  }

  @Override
  public ResponseEntity<IntegrityCheckpointPage> listIntegrityCheckpoints(
      Integer limit, @Nullable String cursor) {
    return ResponseEntity.ok(RestMappers.checkpoints(integrity.list(limit, cursor)));
  }

  @Override
  public ResponseEntity<IntegrityVerification> verifyIntegrity(
      @Nullable IntegrityVerificationRequest request) {
    Long from = request == null ? null : request.getFromRecordNumber();
    return ResponseEntity.ok(RestMappers.verification(integrity.verify(from)));
  }
}

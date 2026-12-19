package ec.edu.mentora.aud.interfaces.rest;

import ec.edu.mentora.aud.application.port.in.AnomalyUseCase;
import ec.edu.mentora.aud.domain.anomaly.AnomalyType;
import ec.edu.mentora.aud.interfaces.rest.api.AnomaliesApi;
import ec.edu.mentora.aud.interfaces.rest.model.AnomalyAlertPage;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** The alerts of the institution of the token. */
@RestController
class AnomaliesController implements AnomaliesApi {
  private final AnomalyUseCase anomalies;

  AnomaliesController(AnomalyUseCase anomalies) {
    this.anomalies = anomalies;
  }

  @Override
  public ResponseEntity<AnomalyAlertPage> listAnomalyAlerts(
      ec.edu.mentora.aud.interfaces.rest.model.@Nullable AnomalyType type,
      Integer limit,
      @Nullable String cursor) {
    AnomalyType filter = type == null ? null : AnomalyType.valueOf(type.name());
    return ResponseEntity.ok(RestMappers.alerts(anomalies.list(filter, limit, cursor)));
  }
}

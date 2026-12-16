package ec.edu.mentora.aud.interfaces.rest;

import ec.edu.mentora.aud.application.port.in.BreachUseCase;
import ec.edu.mentora.aud.application.port.in.BreachUseCase.NewBreach;
import ec.edu.mentora.aud.interfaces.rest.api.BreachesApi;
import ec.edu.mentora.aud.interfaces.rest.model.BreachPage;
import ec.edu.mentora.aud.interfaces.rest.model.BreachRegistration;
import ec.edu.mentora.aud.interfaces.rest.model.BreachReport;
import ec.edu.mentora.aud.interfaces.security.Caller;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** The security breaches of the institution of the token. */
@RestController
class BreachesController implements BreachesApi {
  private final BreachUseCase breaches;

  BreachesController(BreachUseCase breaches) {
    this.breaches = breaches;
  }

  @Override
  public ResponseEntity<BreachReport> registerBreach(BreachRegistration registration) {
    NewBreach breach =
        new NewBreach(
            registration.getKnownAt().toInstant(),
            registration.getSummary(),
            registration.getFrom().toInstant(),
            registration.getTo().toInstant(),
            registration.getActorId(),
            registration.getResourceType());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(RestMappers.report(breaches.register(Caller.id(), breach)));
  }

  @Override
  public ResponseEntity<BreachPage> listBreaches(Integer limit, @Nullable String cursor) {
    return ResponseEntity.ok(RestMappers.breaches(breaches.list(Caller.id(), limit, cursor)));
  }

  @Override
  public ResponseEntity<BreachReport> readBreach(UUID breachId) {
    return breaches
        .read(Caller.id(), breachId)
        .map(report -> ResponseEntity.ok(RestMappers.report(report)))
        .orElseGet(() -> ResponseEntity.notFound().build());
  }
}

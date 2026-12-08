package ec.edu.mentora.idn.interfaces.rest.history;

import ec.edu.mentora.idn.application.port.in.history.HistoryUseCase;
import ec.edu.mentora.idn.domain.history.HistorySubject;
import ec.edu.mentora.idn.interfaces.rest.SignedInUser;
import ec.edu.mentora.idn.interfaces.rest.api.HistoryApi;
import ec.edu.mentora.idn.interfaces.rest.model.HistoryNoteRequest;
import ec.edu.mentora.idn.interfaces.rest.model.HistoryResponse;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter of the history of each record that has one. */
@RestController
public class HistoryController implements HistoryApi {
  private final HistoryUseCase history;
  private final SignedInUser user;

  public HistoryController(HistoryUseCase history, SignedInUser user) {
    this.history = history;
    this.user = user;
  }

  @Override
  public ResponseEntity<HistoryResponse> readKeycloakConfigurationHistory() {
    return read(HistorySubject.keycloakConfiguration(user.institutionId()));
  }

  @Override
  public ResponseEntity<Void> addKeycloakConfigurationNote(HistoryNoteRequest request) {
    return write(HistorySubject.keycloakConfiguration(user.institutionId()), request);
  }

  @Override
  public ResponseEntity<HistoryResponse> readUserHistory(UUID userId) {
    return read(HistorySubject.user(userId));
  }

  @Override
  public ResponseEntity<Void> addUserNote(UUID userId, HistoryNoteRequest request) {
    return write(HistorySubject.user(userId), request);
  }

  private ResponseEntity<HistoryResponse> read(HistorySubject subject) {
    return ResponseEntity.ok(HistoryMapper.response(history.latest(user.institutionId(), subject)));
  }

  private ResponseEntity<Void> write(HistorySubject subject, HistoryNoteRequest request) {
    history.note(user.institutionId(), subject, user.id(), request.getNote());
    return ResponseEntity.noContent().build();
  }
}

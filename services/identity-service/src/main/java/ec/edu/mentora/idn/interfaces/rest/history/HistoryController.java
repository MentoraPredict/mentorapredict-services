package ec.edu.mentora.idn.interfaces.rest.history;

import ec.edu.mentora.idn.application.port.in.history.HistoryUseCase;
import ec.edu.mentora.idn.domain.history.HistoryRecord.FieldChange;
import ec.edu.mentora.idn.domain.history.HistoryRecord.HistoryEntry;
import ec.edu.mentora.idn.domain.history.HistoryRecord.HistorySubject;
import ec.edu.mentora.idn.interfaces.rest.SignedInUser;
import ec.edu.mentora.idn.interfaces.rest.api.HistoryApi;
import ec.edu.mentora.idn.interfaces.rest.model.HistoryChange;
import ec.edu.mentora.idn.interfaces.rest.model.HistoryItem;
import ec.edu.mentora.idn.interfaces.rest.model.HistoryNoteRequest;
import ec.edu.mentora.idn.interfaces.rest.model.HistoryResponse;
import java.time.ZoneOffset;
import java.util.List;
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
  public ResponseEntity<HistoryResponse> readAccessProviderHistory(UUID providerId) {
    return read(HistorySubject.accessProvider(providerId));
  }

  @Override
  public ResponseEntity<Void> addAccessProviderNote(UUID providerId, HistoryNoteRequest request) {
    return write(HistorySubject.accessProvider(providerId), request);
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

  private static final class HistoryMapper {
    private HistoryMapper() {}

    static HistoryResponse response(List<HistoryEntry> entries) {
      return new HistoryResponse(entries.stream().map(HistoryMapper::item).toList());
    }

    private static HistoryItem item(HistoryEntry entry) {
      var content = entry.content();
      HistoryItem item =
          new HistoryItem(
              entry.id(),
              entry.at().atOffset(ZoneOffset.UTC),
              entry.author().userId(),
              content.changes().stream().map(HistoryChanges::of).toList());
      if (entry.author().username() != null) {
        item.setAuthorName(entry.author().username());
      }
      var action = content.action();
      if (action != null) {
        item.setAction(HistoryItem.ActionEnum.valueOf(action.name()));
      }
      if (content.note() != null) {
        item.setNote(content.note());
      }
      return item;
    }

    private static final class HistoryChanges {
      private HistoryChanges() {}

      static HistoryChange of(FieldChange change) {
        HistoryChange answer = new HistoryChange(change.field());
        if (change.before() != null) {
          answer.setBefore(change.before());
        }
        if (change.after() != null) {
          answer.setAfter(change.after());
        }
        return answer;
      }
    }
  }
}

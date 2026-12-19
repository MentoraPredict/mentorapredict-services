package ec.edu.mentora.tenant.interfaces.rest;

import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.tenant.application.port.in.HistoryUseCase;
import ec.edu.mentora.tenant.domain.history.HistoryEntry;
import ec.edu.mentora.tenant.domain.institution.ModuleCatalogue;
import ec.edu.mentora.tenant.interfaces.rest.api.HistoryApi;
import ec.edu.mentora.tenant.interfaces.rest.model.HistoryChange;
import ec.edu.mentora.tenant.interfaces.rest.model.HistoryItem;
import ec.edu.mentora.tenant.interfaces.rest.model.HistoryNoteRequest;
import ec.edu.mentora.tenant.interfaces.rest.model.HistoryResponse;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** REST adapter of the history of the institution and of each module. */
@RestController
public class HistoryController implements HistoryApi {

  private final HistoryUseCase history;

  public HistoryController(HistoryUseCase history) {
    this.history = history;
  }

  @Override
  public ResponseEntity<HistoryResponse> readInstitutionHistory() {
    return read(HistoryUseCase.INSTITUTION);
  }

  @Override
  public ResponseEntity<Void> addInstitutionNote(HistoryNoteRequest request) {
    return write(HistoryUseCase.INSTITUTION, request);
  }

  @Override
  public ResponseEntity<HistoryResponse> readModuleHistory(String code) {
    return read(module(code));
  }

  @Override
  public ResponseEntity<Void> addModuleNote(String code, HistoryNoteRequest request) {
    return write(module(code), request);
  }

  private static String module(String code) {
    if (ModuleCatalogue.initial().stream().noneMatch(module -> module.code().equals(code))) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    return code;
  }

  private ResponseEntity<HistoryResponse> read(String subject) {
    List<HistoryEntry> entries = history.latest(TenantContext.require(), subject);
    return ResponseEntity.ok(
        new HistoryResponse(entries.stream().map(HistoryController::item).toList()));
  }

  private ResponseEntity<Void> write(String subject, HistoryNoteRequest request) {
    history.note(TenantContext.require(), subject, SignedInUser.id(), request.getNote());
    return ResponseEntity.noContent().build();
  }

  private static HistoryItem item(HistoryEntry entry) {
    HistoryItem item =
        new HistoryItem(
            entry.id(),
            entry.at().atOffset(ZoneOffset.UTC),
            entry.changes().stream().map(HistoryController::change).toList());
    item.setAuthorId(entry.authorId());
    if (entry.action() != null) {
      item.setAction(HistoryItem.ActionEnum.valueOf(entry.action().name()));
    }
    item.setNote(entry.note());
    return item;
  }

  private static HistoryChange change(HistoryEntry.Change change) {
    HistoryChange answer = new HistoryChange(change.field());
    answer.setBefore(change.before());
    answer.setAfter(change.after());
    return answer;
  }
}

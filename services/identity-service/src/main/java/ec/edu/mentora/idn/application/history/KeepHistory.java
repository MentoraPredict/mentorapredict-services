package ec.edu.mentora.idn.application.history;

import ec.edu.mentora.idn.application.port.in.history.HistoryUseCase;
import ec.edu.mentora.idn.application.port.out.history.HistoryStorePort;
import ec.edu.mentora.idn.domain.history.HistoryRecord.HistoryEntry;
import ec.edu.mentora.idn.domain.history.HistoryRecord.HistorySubject;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.List;
import java.util.UUID;

@UseCase
public final class KeepHistory implements HistoryUseCase {
  private final HistoryStorePort store;

  public KeepHistory(HistoryStorePort store) {
    this.store = store;
  }

  @Override
  public List<HistoryEntry> latest(UUID institutionId, HistorySubject subject) {
    return store.latest(institutionId, subject);
  }

  @Override
  public void note(UUID institutionId, HistorySubject subject, UUID authorId, String text) {
    store.note(institutionId, subject, authorId, text.strip());
  }
}

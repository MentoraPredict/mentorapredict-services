package ec.edu.mentora.tenant.application.institution;

import ec.edu.mentora.platform.stereotype.UseCase;
import ec.edu.mentora.tenant.application.port.in.HistoryUseCase;
import ec.edu.mentora.tenant.application.port.out.HistoryStorePort;
import ec.edu.mentora.tenant.domain.history.HistoryEntry;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The changes are written by whoever makes them; this only reads them and adds notes. */
@UseCase
public final class KeepHistory implements HistoryUseCase {

  private final HistoryStorePort store;

  public KeepHistory(HistoryStorePort store) {
    this.store = store;
  }

  @Override
  public List<HistoryEntry> latest(UUID institutionId, String subject) {
    return store.latest(institutionId, subject);
  }

  @Override
  public void note(UUID institutionId, String subject, @Nullable UUID authorId, String text) {
    store.note(institutionId, subject, authorId, text.strip());
  }
}

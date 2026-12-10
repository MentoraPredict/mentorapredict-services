package ec.edu.mentora.idn.application.port.in.history;

import ec.edu.mentora.idn.domain.history.HistoryRecord.HistoryEntry;
import ec.edu.mentora.idn.domain.history.HistoryRecord.HistorySubject;
import java.util.List;
import java.util.UUID;

/** The history of a record. Entries can be added but never changed or removed. */
public interface HistoryUseCase {
  /** The most recent entries first. */
  List<HistoryEntry> latest(UUID institutionId, HistorySubject subject);

  void note(UUID institutionId, HistorySubject subject, UUID authorId, String text);
}

package ec.edu.mentora.idn.application.port.out.history;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.history.HistoryRecord.HistoryEntry;
import ec.edu.mentora.idn.domain.history.HistoryRecord.HistorySubject;
import java.util.List;
import java.util.UUID;

/** The stored history. Changes are written by the stores that make them; only notes arrive here. */
public interface HistoryStorePort {
  /**
   * The most recent entries first.
   *
   * @throws ServiceUnavailableException when the history cannot be read
   */
  List<HistoryEntry> latest(UUID institutionId, HistorySubject subject);

  /**
   * Adds a note.
   *
   * @throws ServiceUnavailableException when it cannot be written
   */
  void note(UUID institutionId, HistorySubject subject, UUID authorId, String note);
}

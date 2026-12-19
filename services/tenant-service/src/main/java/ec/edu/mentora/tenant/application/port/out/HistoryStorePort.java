package ec.edu.mentora.tenant.application.port.out;

import ec.edu.mentora.tenant.domain.history.HistoryEntry;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Where the history of the institution and of its modules is read and the notes are kept. */
public interface HistoryStorePort {

  List<HistoryEntry> latest(UUID institutionId, String subject);

  void note(UUID institutionId, String subject, @Nullable UUID authorId, String text);
}

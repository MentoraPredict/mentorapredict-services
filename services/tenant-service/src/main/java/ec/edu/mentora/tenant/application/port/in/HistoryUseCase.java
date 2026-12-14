package ec.edu.mentora.tenant.application.port.in;

import ec.edu.mentora.tenant.domain.history.HistoryEntry;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Reads the history of the institution and of its modules, and adds notes to it. A subject is
 * {@value #INSTITUTION} or the code of a module.
 */
public interface HistoryUseCase {

  String INSTITUTION = "INSTITUTION";

  /** The most recent entries first. Empty when the subject does not exist. */
  List<HistoryEntry> latest(UUID institutionId, String subject);

  void note(UUID institutionId, String subject, @Nullable UUID authorId, String text);
}

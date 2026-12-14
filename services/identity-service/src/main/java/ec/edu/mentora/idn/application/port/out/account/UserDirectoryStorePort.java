package ec.edu.mentora.idn.application.port.out.account;

import ec.edu.mentora.idn.domain.account.DirectoryUser;
import ec.edu.mentora.idn.domain.account.DirectoryUser.Profile;
import ec.edu.mentora.idn.domain.history.HistoryRecord;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** The users of an institution as the list shows them. */
public interface UserDirectoryStorePort {

  List<DirectoryUser> findAll(UUID institutionId);

  Optional<DirectoryUser> find(UUID institutionId, UUID userId);

  /** Keeps the profile and writes the change in the history, both or neither. */
  void save(UUID institutionId, UUID userId, Profile profile, HistoryRecord record);
}

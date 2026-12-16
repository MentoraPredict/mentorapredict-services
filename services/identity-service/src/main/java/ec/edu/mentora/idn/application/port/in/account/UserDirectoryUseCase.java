package ec.edu.mentora.idn.application.port.in.account;

import ec.edu.mentora.idn.domain.account.DirectoryUser;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Lists the users of an institution and changes their names and photos. */
public interface UserDirectoryUseCase {

  List<DirectoryUser> list(UUID institutionId);

  Optional<DirectoryUser> find(UUID institutionId, UUID userId);

  UpdateResult update(UUID institutionId, UUID userId, ProfileRequest request, UUID authorId);

  /** The data as it arrived; it is checked before anything is kept. */
  record ProfileRequest(
      String firstName, @Nullable String secondName, String surname, @Nullable String picture) {}

  record UpdateResult(Status status, @Nullable DirectoryUser user) {

    public static UpdateResult updated(DirectoryUser user) {
      return new UpdateResult(Status.UPDATED, user);
    }

    public static UpdateResult of(Status status) {
      return new UpdateResult(status, null);
    }

    public enum Status {
      UPDATED,
      INVALID,
      USER_NOT_FOUND
    }
  }
}

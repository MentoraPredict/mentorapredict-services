package ec.edu.mentora.idn.application.account;

import ec.edu.mentora.idn.application.port.in.account.UserDirectoryUseCase;
import ec.edu.mentora.idn.application.port.out.account.UserDirectoryStorePort;
import ec.edu.mentora.idn.domain.account.DirectoryUser;
import ec.edu.mentora.idn.domain.account.DirectoryUser.Profile;
import ec.edu.mentora.idn.domain.account.DirectoryUser.ProfileChange;
import ec.edu.mentora.idn.domain.account.PersonName;
import ec.edu.mentora.idn.domain.history.HistoryRecord;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The history and the logs name the fields that changed, never what they hold. */
@UseCase
public final class ManageUserDirectory implements UserDirectoryUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(ManageUserDirectory.class);

  private final UserDirectoryStorePort users;

  public ManageUserDirectory(UserDirectoryStorePort users) {
    this.users = users;
  }

  @Override
  public List<DirectoryUser> list(UUID institutionId) {
    return users.findAll(institutionId);
  }

  @Override
  public Optional<DirectoryUser> find(UUID institutionId, UUID userId) {
    return users.find(institutionId, userId);
  }

  @Override
  public UpdateResult update(
      UUID institutionId, UUID userId, ProfileRequest request, UUID authorId) {
    ProfileChange change;
    try {
      change =
          new ProfileChange(
              new PersonName(request.firstName(), request.secondName(), request.surname()),
              request.picture());
    } catch (IllegalArgumentException invalid) {
      return UpdateResult.of(UpdateResult.Status.INVALID);
    }
    DirectoryUser user = users.find(institutionId, userId).orElse(null);
    if (user == null) {
      return UpdateResult.of(UpdateResult.Status.USER_NOT_FOUND);
    }
    Profile next = change.applyTo(user.profile());
    List<String> changed = changedFields(user.profile(), next);
    if (!changed.isEmpty()) {
      users.save(
          institutionId, userId, next, HistoryRecord.userProfileChanged(userId, authorId, changed));
      LOG.info("User profile changed: userId={} authorId={}", userId, authorId);
    }
    return UpdateResult.updated(
        new DirectoryUser(
            userId, user.username(), next, user.method(), user.active(), user.roles()));
  }

  private static List<String> changedFields(Profile before, Profile after) {
    List<String> changed = new ArrayList<>();
    if (!Objects.equals(before.firstName(), after.firstName())) {
      changed.add("firstName");
    }
    if (!Objects.equals(before.secondName(), after.secondName())) {
      changed.add("secondName");
    }
    if (!Objects.equals(before.surname(), after.surname())) {
      changed.add("surname");
    }
    if (!Objects.equals(before.picture(), after.picture())) {
      changed.add("picture");
    }
    return changed;
  }
}

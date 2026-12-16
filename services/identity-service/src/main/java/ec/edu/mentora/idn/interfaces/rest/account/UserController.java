package ec.edu.mentora.idn.interfaces.rest.account;

import ec.edu.mentora.idn.application.port.in.account.KeycloakLinkUseCase;
import ec.edu.mentora.idn.application.port.in.account.UserDirectoryUseCase;
import ec.edu.mentora.idn.application.port.in.account.UserDirectoryUseCase.ProfileRequest;
import ec.edu.mentora.idn.application.port.in.account.UserDirectoryUseCase.UpdateResult;
import ec.edu.mentora.idn.domain.account.DirectoryUser;
import ec.edu.mentora.idn.interfaces.rest.SignedInUser;
import ec.edu.mentora.idn.interfaces.rest.api.UsersApi;
import ec.edu.mentora.idn.interfaces.rest.model.AccessProviderKind;
import ec.edu.mentora.idn.interfaces.rest.model.UserItem;
import ec.edu.mentora.idn.interfaces.rest.model.UserProfileChange;
import ec.edu.mentora.idn.interfaces.rest.model.UsersResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * REST adapter of the users of the institution. The answers carry names and photos, so they must
 * not be cached.
 */
@RestController
public class UserController implements UsersApi {

  private static final String NO_STORE = "no-store";

  private final UserDirectoryUseCase users;
  private final KeycloakLinkUseCase accounts;
  private final SignedInUser user;

  public UserController(
      UserDirectoryUseCase users, KeycloakLinkUseCase accounts, SignedInUser user) {
    this.users = users;
    this.accounts = accounts;
    this.user = user;
  }

  /** With a user name it looks one user up; without one it lists them all. */
  @Override
  public ResponseEntity<UsersResponse> readUsers(@Nullable String username) {
    UUID institution = user.institutionId();
    if (username == null) {
      return answer(new UsersResponse().users(items(users.list(institution))));
    }
    UUID found = accounts.userNamed(institution, username).orElse(null);
    if (found == null) {
      return ResponseEntity.notFound().build();
    }
    return answer(
        new UsersResponse()
            .userId(found)
            .users(items(users.find(institution, found).stream().toList())));
  }

  @Override
  public ResponseEntity<UserItem> updateUser(UUID userId, UserProfileChange change) {
    UpdateResult result =
        users.update(
            user.institutionId(),
            userId,
            new ProfileRequest(
                change.getFirstName(),
                change.getSecondName(),
                change.getSurname(),
                change.getPicture()),
            user.id());
    return switch (result.status()) {
      case UPDATED ->
          ResponseEntity.ok()
              .header("Cache-Control", NO_STORE)
              .body(item(Objects.requireNonNull(result.user())));
      case INVALID -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
      case USER_NOT_FOUND -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    };
  }

  private static ResponseEntity<UsersResponse> answer(UsersResponse body) {
    return ResponseEntity.ok().header("Cache-Control", NO_STORE).body(body);
  }

  private static List<UserItem> items(List<DirectoryUser> found) {
    return new ArrayList<>(found.stream().map(UserController::item).toList());
  }

  private static UserItem item(DirectoryUser found) {
    var profile = found.profile();
    // A new Keycloak account has no user name here yet; its identifier stands for it.
    String username = found.username() == null ? found.userId().toString() : found.username();
    String joined =
        Stream.of(profile.firstName(), profile.secondName(), profile.surname())
            .filter(Objects::nonNull)
            .collect(Collectors.joining(" "));
    UserItem item =
        new UserItem(
            found.userId(),
            username,
            joined.isEmpty() ? username : joined,
            new ArrayList<>(found.roles()),
            AccessProviderKind.valueOf(found.method().name()),
            found.active());
    item.setFirstName(profile.firstName());
    item.setSecondName(profile.secondName());
    item.setSurname(profile.surname());
    item.setPicture(profile.picture());
    return item;
  }
}

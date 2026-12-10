package ec.edu.mentora.idn.interfaces.rest.link;

import ec.edu.mentora.idn.application.port.in.account.KeycloakLinkUseCase;
import ec.edu.mentora.idn.application.port.in.account.KeycloakLinkUseCase.FoundKeycloakAccount;
import ec.edu.mentora.idn.application.port.in.account.KeycloakLinkUseCase.UserKeycloakLink;
import ec.edu.mentora.idn.interfaces.rest.SignedInUser;
import ec.edu.mentora.idn.interfaces.rest.api.KeycloakAccountsApi;
import ec.edu.mentora.idn.interfaces.rest.api.UsersApi;
import ec.edu.mentora.idn.interfaces.rest.model.KeycloakAccountItem;
import ec.edu.mentora.idn.interfaces.rest.model.KeycloakAccountLinkRequest;
import ec.edu.mentora.idn.interfaces.rest.model.KeycloakAccountsResponse;
import ec.edu.mentora.idn.interfaces.rest.model.UserKeycloakAccount;
import ec.edu.mentora.idn.interfaces.rest.model.UserReference;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST adapter of the links between users and accounts of Keycloak, and of the lookup of the user
 * an administrator wants to link. The answers that show accounts of Keycloak must not be cached.
 */
@RestController
public class KeycloakAccountController implements KeycloakAccountsApi, UsersApi {

  private static final String NO_STORE = "no-store";

  private final KeycloakLinkUseCase accounts;
  private final SignedInUser user;

  public KeycloakAccountController(KeycloakLinkUseCase accounts, SignedInUser user) {
    this.accounts = accounts;
    this.user = user;
  }

  @Override
  public ResponseEntity<KeycloakAccountsResponse> searchKeycloakAccounts(String query) {
    List<FoundKeycloakAccount> found = accounts.search(user.institutionId(), query);
    return ResponseEntity.ok()
        .header("Cache-Control", NO_STORE)
        .body(new KeycloakAccountsResponse(found.stream().map(this::item).toList()));
  }

  @Override
  public ResponseEntity<UserKeycloakAccount> readUserKeycloakAccount(UUID userId) {
    return accounts
        .linkOf(user.institutionId(), userId)
        .map(this::answer)
        .map(link -> ResponseEntity.ok().header("Cache-Control", NO_STORE).body(link))
        .orElseGet(() -> ResponseEntity.notFound().build());
  }

  @Override
  public ResponseEntity<Void> linkUserKeycloakAccount(
      UUID userId, KeycloakAccountLinkRequest request) {
    return LinkRefusals.answer(
        accounts.link(user.institutionId(), userId, request.getSubject(), user.id()));
  }

  @Override
  public ResponseEntity<Void> unlinkUserKeycloakAccount(UUID userId) {
    return accounts.unlink(user.institutionId(), userId, user.id())
        ? ResponseEntity.noContent().build()
        : ResponseEntity.notFound().build();
  }

  @Override
  public ResponseEntity<UserReference> findUser(String username) {
    return accounts
        .userNamed(user.institutionId(), username)
        .map(id -> ResponseEntity.ok(new UserReference(id)))
        .orElseGet(() -> ResponseEntity.notFound().build());
  }

  private UserKeycloakAccount answer(UserKeycloakLink link) {
    var account = link.account();
    UserKeycloakAccount answer = new UserKeycloakAccount(link.subject(), account != null);
    if (account != null) {
      answer.setUsername(account.username());
      if (account.email() != null) {
        answer.setEmail(account.email());
      }
    }
    return answer;
  }

  private KeycloakAccountItem item(FoundKeycloakAccount found) {
    var account = found.account();
    KeycloakAccountItem item = new KeycloakAccountItem(account.subject(), account.username());
    if (account.email() != null) {
      item.setEmail(account.email());
    }
    if (account.firstName() != null) {
      item.setFirstName(account.firstName());
    }
    if (account.lastName() != null) {
      item.setLastName(account.lastName());
    }
    if (found.linkedUserId() != null) {
      item.setLinkedUserId(found.linkedUserId());
    }
    return item;
  }
}

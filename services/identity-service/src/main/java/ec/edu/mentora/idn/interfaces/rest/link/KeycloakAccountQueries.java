package ec.edu.mentora.idn.interfaces.rest.link;

import ec.edu.mentora.idn.application.port.in.account.FindKeycloakAccountsUseCase;
import ec.edu.mentora.idn.interfaces.rest.SignedInUser;
import ec.edu.mentora.idn.interfaces.rest.model.KeycloakAccountsResponse;
import ec.edu.mentora.idn.interfaces.rest.model.UserKeycloakAccount;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import ec.edu.mentora.idn.application.port.in.account.FoundKeycloakAccount;
import ec.edu.mentora.idn.application.port.in.account.UserKeycloakLink;
import java.util.List;
import ec.edu.mentora.idn.interfaces.rest.model.KeycloakAccountItem;

/** Answers that show accounts of Keycloak, which must not be cached. */
@Component
class KeycloakAccountQueries {
  private final FindKeycloakAccountsUseCase accounts;
  private final SignedInUser user;

  KeycloakAccountQueries(FindKeycloakAccountsUseCase accounts, SignedInUser user) {
    this.accounts = accounts;
    this.user = user;
  }

  ResponseEntity<KeycloakAccountsResponse> search(String query) {
    return ResponseEntity.ok()
        .header("Cache-Control", "no-store")
        .body(KeycloakAccountMapper.response(accounts.search(user.institutionId(), query)));
  }

  ResponseEntity<UserKeycloakAccount> linkOf(UUID userId) {
    return accounts
        .linkOf(user.institutionId(), userId)
        .map(KeycloakAccountMapper::link)
        .map(link -> ResponseEntity.ok().header("Cache-Control", "no-store").body(link))
        .orElseGet(() -> ResponseEntity.notFound().build());
  }

  private static final class KeycloakAccountMapper {
    private KeycloakAccountMapper() {}

    static KeycloakAccountsResponse response(List<FoundKeycloakAccount> found) {
      return new KeycloakAccountsResponse(found.stream().map(KeycloakAccountItems::of).toList());
    }

    static UserKeycloakAccount link(UserKeycloakLink link) {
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

    private static final class KeycloakAccountItems {
      private KeycloakAccountItems() {}

      static KeycloakAccountItem of(FoundKeycloakAccount found) {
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
  }
}

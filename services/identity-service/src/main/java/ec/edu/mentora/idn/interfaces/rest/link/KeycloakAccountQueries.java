package ec.edu.mentora.idn.interfaces.rest.link;

import ec.edu.mentora.idn.application.port.in.account.FindKeycloakAccountsUseCase;
import ec.edu.mentora.idn.interfaces.rest.SignedInUser;
import ec.edu.mentora.idn.interfaces.rest.model.KeycloakAccountsResponse;
import ec.edu.mentora.idn.interfaces.rest.model.UserKeycloakAccount;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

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
}

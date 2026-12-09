package ec.edu.mentora.idn.interfaces.rest.link;

import ec.edu.mentora.idn.interfaces.rest.api.KeycloakAccountsApi;
import ec.edu.mentora.idn.interfaces.rest.model.KeycloakAccountLinkRequest;
import ec.edu.mentora.idn.interfaces.rest.model.KeycloakAccountsResponse;
import ec.edu.mentora.idn.interfaces.rest.model.UserKeycloakAccount;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter of the links between users and accounts of Keycloak. */
@RestController
public class KeycloakAccountController implements KeycloakAccountsApi {
  private final KeycloakAccountQueries queries;
  private final KeycloakAccountChanges changes;

  public KeycloakAccountController(KeycloakAccountQueries queries, KeycloakAccountChanges changes) {
    this.queries = queries;
    this.changes = changes;
  }

  @Override
  public ResponseEntity<KeycloakAccountsResponse> searchKeycloakAccounts(String query) {
    return queries.search(query);
  }

  @Override
  public ResponseEntity<UserKeycloakAccount> readUserKeycloakAccount(UUID userId) {
    return queries.linkOf(userId);
  }

  @Override
  public ResponseEntity<Void> linkUserKeycloakAccount(
      UUID userId, KeycloakAccountLinkRequest request) {
    return changes.link(userId, request.getSubject());
  }

  @Override
  public ResponseEntity<Void> unlinkUserKeycloakAccount(UUID userId) {
    return changes.unlink(userId);
  }
}

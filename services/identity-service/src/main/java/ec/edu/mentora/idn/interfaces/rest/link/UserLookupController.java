package ec.edu.mentora.idn.interfaces.rest.link;

import ec.edu.mentora.idn.application.port.in.account.FindKeycloakAccountsUseCase;
import ec.edu.mentora.idn.interfaces.rest.SignedInUser;
import ec.edu.mentora.idn.interfaces.rest.api.UsersApi;
import ec.edu.mentora.idn.interfaces.rest.model.UserReference;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** Finds the user an administrator wants to link. */
@RestController
public class UserLookupController implements UsersApi {
  private final FindKeycloakAccountsUseCase accounts;
  private final SignedInUser user;

  public UserLookupController(FindKeycloakAccountsUseCase accounts, SignedInUser user) {
    this.accounts = accounts;
    this.user = user;
  }

  @Override
  public ResponseEntity<UserReference> findUser(String username) {
    return accounts
        .userNamed(user.institutionId(), username)
        .map(id -> ResponseEntity.ok(new UserReference(id)))
        .orElseGet(() -> ResponseEntity.notFound().build());
  }
}

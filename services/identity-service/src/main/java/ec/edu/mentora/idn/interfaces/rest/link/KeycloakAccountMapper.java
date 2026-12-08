package ec.edu.mentora.idn.interfaces.rest.link;

import ec.edu.mentora.idn.application.port.in.account.FoundKeycloakAccount;
import ec.edu.mentora.idn.application.port.in.account.UserKeycloakLink;
import ec.edu.mentora.idn.interfaces.rest.model.KeycloakAccountsResponse;
import ec.edu.mentora.idn.interfaces.rest.model.UserKeycloakAccount;
import java.util.List;

final class KeycloakAccountMapper {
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
}

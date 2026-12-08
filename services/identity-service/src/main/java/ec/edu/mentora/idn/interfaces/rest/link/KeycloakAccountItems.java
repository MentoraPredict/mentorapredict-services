package ec.edu.mentora.idn.interfaces.rest.link;

import ec.edu.mentora.idn.application.port.in.account.FoundKeycloakAccount;
import ec.edu.mentora.idn.interfaces.rest.model.KeycloakAccountItem;

final class KeycloakAccountItems {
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

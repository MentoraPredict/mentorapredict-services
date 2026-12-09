package ec.edu.mentora.idn.application.port.in.account;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** What an administrator looks up before linking an account. */
public interface FindKeycloakAccountsUseCase {
  List<FoundKeycloakAccount> search(UUID institutionId, String text);

  /** Empty when the user is not linked to any account. */
  Optional<UserKeycloakLink> linkOf(UUID institutionId, UUID userId);

  Optional<UUID> userNamed(UUID institutionId, String username);
}

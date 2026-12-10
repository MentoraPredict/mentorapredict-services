package ec.edu.mentora.idn.application.port.out.account;

import ec.edu.mentora.idn.domain.account.KeycloakAccount.AccountLink;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** Serializes changes for the same person and commits them atomically. */
public interface AccountCreationStorePort {
  <T> T forPerson(UUID institutionId, UUID personId, Supplier<T> operation);

  Optional<UUID> findAccount(UUID institutionId, UUID personId);

  /** Tells whether the person is already a user of the institution, with or without Keycloak. */
  boolean isUser(UUID institutionId, UUID personId);

  boolean recordCreation(AccountLink link);
}

package ec.edu.mentora.idn.application.port.out.account;

import ec.edu.mentora.idn.domain.account.LocalCredential.LocalAccount;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** Keeps the local accounts that administer the system and belong to no person. */
public interface AdministratorStorePort {

  /** Serializes the changes of one user name and commits them atomically. */
  <T> T forUsername(UUID institutionId, String username, Supplier<T> operation);

  /** The local account with that user name, whoever it belongs to. */
  Optional<LocalAccount> find(UUID institutionId, String username);

  /** Whether that user is an account without a person. */
  boolean isAdministrative(UUID institutionId, UUID userId);

  /**
   * Records a new user with the administrator role and a temporary password. No person is announced
   * to other services.
   */
  LocalAccount create(UUID institutionId, String username, String passwordHash);

  /** The same, with a password that is not temporary: for an account no person signs in with. */
  LocalAccount createWithLastingPassword(UUID institutionId, String username, String passwordHash);
}

package ec.edu.mentora.idn.application.port.out.account;

import ec.edu.mentora.idn.domain.account.LocalCredential.LocalAccount;
import ec.edu.mentora.idn.domain.account.PersonName;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/** Keeps the local accounts of each institution. */
public interface LocalAccountStorePort {

  /** Serializes the changes of one person and commits them atomically. */
  <T> T forPerson(UUID institutionId, UUID personId, Supplier<T> operation);

  /** The local account of a person, if they have one. */
  Optional<LocalAccount> find(UUID institutionId, UUID personId);

  /**
   * The user names of the institution that start with the base. Until the operation ends, nobody
   * else takes one of them.
   */
  Set<String> usernamesStartingWith(UUID institutionId, String base);

  /**
   * Records the account of a person who has none, with a temporary password, making them a user of
   * the institution if they were not one yet.
   *
   * @param passwordHash the slow hash of the password; the password itself is never kept
   */
  @SuppressWarnings("checkstyle:ParameterNumber") // Each one is a different datum of the account.
  LocalAccount create(
      UUID institutionId, UUID personId, PersonName name, String username, String passwordHash);

  /** Replaces a password the person has not changed yet. */
  void renewTemporaryPassword(UUID institutionId, UUID userId, String passwordHash);
}

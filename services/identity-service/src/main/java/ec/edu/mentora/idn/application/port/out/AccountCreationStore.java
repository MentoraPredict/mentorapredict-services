package ec.edu.mentora.idn.application.port.out;

import ec.edu.mentora.idn.domain.AccountLink;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** Serializes changes for the same person and commits them atomically. */
public interface AccountCreationStore {
  <T> T forPerson(UUID institutionId, UUID personId, Supplier<T> operation);

  Optional<UUID> findAccount(UUID institutionId, UUID personId);

  boolean recordCreation(AccountLink link);
}

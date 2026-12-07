package ec.edu.mentora.idn.application.account;

import ec.edu.mentora.idn.application.port.in.account.CreateLocalAccountResult;
import ec.edu.mentora.idn.application.port.in.account.CreateLocalAccountResult.Status;
import ec.edu.mentora.idn.application.port.in.account.CreateLocalAccountUseCase;
import ec.edu.mentora.idn.application.port.out.account.LocalAccountStorePort;
import ec.edu.mentora.idn.application.port.out.account.PersonLookupPort;
import ec.edu.mentora.idn.domain.account.LocalAccount;
import ec.edu.mentora.idn.domain.account.PersonName;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Optional;
import java.util.UUID;

/**
 * Confirms the person and records their account with the hash of a temporary password, which is
 * answered once and never kept.
 */
@UseCase
public final class CreateLocalAccount implements CreateLocalAccountUseCase {
  private final PersonLookupPort people;
  private final LocalAccountStorePort accounts;
  private final TemporaryCredentials temporary;

  public CreateLocalAccount(
      PersonLookupPort people, LocalAccountStorePort accounts, TemporaryCredentials temporary) {
    this.people = people;
    this.accounts = accounts;
    this.temporary = temporary;
  }

  @Override
  public CreateLocalAccountResult execute(UUID institutionId, UUID personId, PersonName name) {
    try {
      return accounts.forPerson(
          institutionId, personId, () -> createOrReissue(institutionId, personId, name));
    } catch (IllegalStateException unavailable) {
      return CreateLocalAccountResult.of(Status.UNAVAILABLE);
    }
  }

  private CreateLocalAccountResult createOrReissue(
      UUID institutionId, UUID personId, PersonName name) {
    if (!people.existsInInstitution(institutionId, personId)) {
      return CreateLocalAccountResult.of(Status.PERSON_NOT_CONFIRMED);
    }
    Optional<LocalAccount> existing = accounts.find(institutionId, personId);
    if (existing.isEmpty()) {
      return create(institutionId, personId, name);
    }
    LocalAccount account = existing.orElseThrow();
    return account.temporaryPassword()
        ? reissue(institutionId, account)
        : CreateLocalAccountResult.of(Status.CONFLICT);
  }

  private CreateLocalAccountResult create(UUID institutionId, UUID personId, PersonName name) {
    String username =
        name.username(accounts.usernamesStartingWith(institutionId, name.usernameBase()));
    return temporary.issue(
        Status.CREATED, hash -> accounts.create(institutionId, personId, username, hash));
  }

  private CreateLocalAccountResult reissue(UUID institutionId, LocalAccount account) {
    return temporary.issue(
        Status.REISSUED,
        hash -> {
          accounts.renewTemporaryPassword(institutionId, account.userId(), hash);
          return account;
        });
  }
}

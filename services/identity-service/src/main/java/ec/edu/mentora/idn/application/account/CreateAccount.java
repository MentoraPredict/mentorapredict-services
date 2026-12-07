package ec.edu.mentora.idn.application.account;

import static ec.edu.mentora.idn.application.port.in.account.CreateAccountResult.Status.ALREADY_CREATED;
import static ec.edu.mentora.idn.application.port.in.account.CreateAccountResult.Status.CONFLICT;
import static ec.edu.mentora.idn.application.port.in.account.CreateAccountResult.Status.CREATED;
import static ec.edu.mentora.idn.application.port.in.account.CreateAccountResult.Status.PERSON_NOT_CONFIRMED;
import static ec.edu.mentora.idn.application.port.in.account.CreateAccountResult.Status.UNAVAILABLE;

import ec.edu.mentora.idn.application.port.in.account.CreateAccountResult;
import ec.edu.mentora.idn.application.port.in.account.CreateAccountUseCase;
import ec.edu.mentora.idn.application.port.out.account.AccountCreationStorePort;
import ec.edu.mentora.idn.application.port.out.account.AccountProvisioningPort;
import ec.edu.mentora.idn.application.port.out.account.PersonLookupPort;
import ec.edu.mentora.idn.domain.account.AccountLink;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** Confirms the person and commits the account link and pending events. */
@UseCase
public final class CreateAccount implements CreateAccountUseCase {
  private final PersonLookupPort people;
  private final AccountProvisioningPort accounts;
  private final AccountCreationStorePort creations;

  public CreateAccount(
      PersonLookupPort people,
      AccountProvisioningPort accounts,
      AccountCreationStorePort creations) {
    this.people = people;
    this.accounts = accounts;
    this.creations = creations;
  }

  @Override
  public CreateAccountResult execute(UUID institutionId, UUID personId, String email) {
    String normalizedEmail = email.strip().toLowerCase(Locale.ROOT);
    try {
      return creations.forPerson(
          institutionId, personId, () -> createOrRecover(institutionId, personId, normalizedEmail));
    } catch (IllegalStateException unavailable) {
      return new CreateAccountResult(UNAVAILABLE, null);
    }
  }

  private CreateAccountResult createOrRecover(UUID institutionId, UUID personId, String email) {
    if (!people.existsInInstitution(institutionId, personId)) {
      return new CreateAccountResult(PERSON_NOT_CONFIRMED, null);
    }
    Optional<UUID> linked = creations.findAccount(institutionId, personId);
    if (linked.isPresent()) {
      UUID accountId = linked.orElseThrow();
      return accounts.matchesAccount(institutionId, personId, email, accountId)
          ? new CreateAccountResult(ALREADY_CREATED, accountId)
          : new CreateAccountResult(CONFLICT, null);
    }
    // A user without a Keycloak account has a local one; they cannot be given both yet, and nothing
    // must be left behind in Keycloak.
    if (creations.isUser(institutionId, personId)) {
      return new CreateAccountResult(CONFLICT, null);
    }
    Optional<UUID> account = accounts.ensureAccount(institutionId, personId, email);
    if (account.isEmpty()) {
      return new CreateAccountResult(CONFLICT, null);
    }
    UUID accountId = account.orElseThrow();
    AccountLink link = new AccountLink(institutionId, personId, accountId);
    if (!creations.recordCreation(link)) {
      return new CreateAccountResult(CONFLICT, null);
    }
    return new CreateAccountResult(CREATED, accountId);
  }
}

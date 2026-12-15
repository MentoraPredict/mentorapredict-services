package ec.edu.mentora.idn.application.account;

import static ec.edu.mentora.idn.application.port.in.account.PersonAccountUseCase.CreateAccountResult.Status.ALREADY_CREATED;
import static ec.edu.mentora.idn.application.port.in.account.PersonAccountUseCase.CreateAccountResult.Status.CONFLICT;
import static ec.edu.mentora.idn.application.port.in.account.PersonAccountUseCase.CreateAccountResult.Status.CREATED;
import static ec.edu.mentora.idn.application.port.in.account.PersonAccountUseCase.CreateAccountResult.Status.PERSON_NOT_CONFIRMED;

import ec.edu.mentora.idn.application.access.AccessProviderRegistry;
import ec.edu.mentora.idn.application.port.in.account.PersonAccountUseCase;
import ec.edu.mentora.idn.application.port.out.account.AccountCreationStorePort;
import ec.edu.mentora.idn.application.port.out.account.PersonLookupPort;
import ec.edu.mentora.idn.application.port.out.account.PersonRegistrationStorePort;
import ec.edu.mentora.idn.application.port.out.provider.UserProvisioningPort;
import ec.edu.mentora.idn.application.port.out.provider.UserProvisioningPort.NewUser;
import ec.edu.mentora.idn.application.port.out.provider.UserProvisioningPort.ProvisioningOutcome;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.access.ProviderKind.ProviderRef;
import ec.edu.mentora.idn.domain.account.KeycloakAccount.AccountLink;
import ec.edu.mentora.idn.domain.account.PersonName.PersonRegistration;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps the people the people service registered, and gives the confirmed ones the account that
 * identity-service creates in the Keycloak of the installation.
 */
@UseCase
public final class ManagePersonAccounts implements PersonAccountUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(ManagePersonAccounts.class);
  private final PersonLookupPort people;
  private final AccountCreationStorePort creations;
  private final PersonRegistrationStorePort registrations;
  private final AccessProviderRegistry registry;

  public ManagePersonAccounts(
      PersonLookupPort people,
      AccountCreationStorePort creations,
      PersonRegistrationStorePort registrations,
      AccessProviderRegistry registry) {
    this.people = people;
    this.creations = creations;
    this.registrations = registrations;
    this.registry = registry;
  }

  /** The store discards stale revisions, so events may be repeated or arrive late. */
  @Override
  public void applyRegistration(UUID institutionId, PersonRegistration registration) {
    registrations.apply(institutionId, registration);
  }

  @Override
  public CreateAccountResult createAccount(UUID institutionId, UUID personId, String email) {
    String normalizedEmail = email.strip().toLowerCase(Locale.ROOT);
    CreateAccountResult result =
        creations.forPerson(
            institutionId,
            personId,
            () -> createOrRecover(institutionId, personId, normalizedEmail));
    log(personId, result);
    return result;
  }

  private static void log(UUID personId, CreateAccountResult result) {
    if (result.status() == CREATED) {
      LOG.info(
          "Account created: kind=KEYCLOAK personId={} accountId={}", personId, result.accountId());
    } else if (result.status() == CONFLICT) {
      LOG.warn("Account not created: kind=KEYCLOAK reason=CONFLICT personId={}", personId);
    }
  }

  private CreateAccountResult createOrRecover(UUID institutionId, UUID personId, String email) {
    if (!people.existsInInstitution(institutionId, personId)) {
      return new CreateAccountResult(PERSON_NOT_CONFIRMED, null);
    }
    Optional<UUID> linked = creations.findAccount(institutionId, personId);
    if (linked.isPresent()) {
      UUID accountId = linked.orElseThrow();
      return holds(institutionId, new NewUser(personId, email), accountId)
          ? new CreateAccountResult(ALREADY_CREATED, accountId)
          : new CreateAccountResult(CONFLICT, null);
    }
    // A user without a Keycloak account has a local one; they cannot be given both yet, and nothing
    // must be left behind in Keycloak.
    if (creations.isUser(institutionId, personId)) {
      return new CreateAccountResult(CONFLICT, null);
    }
    Optional<UUID> account = ensure(institutionId, new NewUser(personId, email));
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

  /** The identifier of the account, or empty when another one holds the data of this person. */
  private Optional<UUID> ensure(UUID institutionId, NewUser user) {
    ProvisioningOutcome outcome = adapter().ensureUser(provider(institutionId), user);
    return outcome instanceof ProvisioningOutcome.Ready ready
        ? Optional.of(UUID.fromString(ready.externalSubject()))
        : Optional.empty();
  }

  /** Whether that account is still the one of the person. */
  private boolean holds(UUID institutionId, NewUser user, UUID accountId) {
    return adapter().holds(provider(institutionId), user, accountId.toString());
  }

  private UserProvisioningPort adapter() {
    return registry
        .find(ProviderKind.KEYCLOAK, UserProvisioningPort.class)
        .orElseThrow(() -> new IllegalStateException("Keycloak accounts have no adapter"));
  }

  private static ProviderRef provider(UUID institutionId) {
    return new ProviderRef(
        institutionId, AccessProviders.ownAccountsId(institutionId), ProviderKind.KEYCLOAK);
  }
}

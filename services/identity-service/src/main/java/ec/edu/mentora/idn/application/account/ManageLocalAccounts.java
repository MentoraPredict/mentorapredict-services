package ec.edu.mentora.idn.application.account;

import ec.edu.mentora.idn.application.port.in.account.LocalAccountUseCase;
import ec.edu.mentora.idn.application.port.out.account.AdministratorStorePort;
import ec.edu.mentora.idn.application.port.out.account.LocalAccountStorePort;
import ec.edu.mentora.idn.application.port.out.account.PersonLookupPort;
import ec.edu.mentora.idn.domain.account.LocalCredential.LocalAccount;
import ec.edu.mentora.idn.domain.account.LocalCredential.LocalPasswordPolicy;
import ec.edu.mentora.idn.domain.account.LocalCredential.LocalUsername;
import ec.edu.mentora.idn.domain.account.PersonName;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Records local accounts with the hash of a temporary password, which is answered once and never
 * kept: the account of a person already confirmed in the institution, the account of an
 * administrator that belongs to no person, and the accounts the service is started with, created
 * once: the first administrator and the one of the load tests.
 */
@UseCase
public final class ManageLocalAccounts implements LocalAccountUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(ManageLocalAccounts.class);
  private final PersonLookupPort people;
  private final LocalAccountStorePort accounts;
  private final AdministratorStorePort administrators;
  private final TemporaryCredentials temporary;

  public ManageLocalAccounts(
      PersonLookupPort people,
      LocalAccountStorePort accounts,
      AdministratorStorePort administrators,
      TemporaryCredentials temporary) {
    this.people = people;
    this.accounts = accounts;
    this.administrators = administrators;
    this.temporary = temporary;
  }

  @Override
  public CreateLocalAccountResult createForPerson(
      UUID institutionId, UUID personId, PersonName name) {
    CreateLocalAccountResult result =
        accounts.forPerson(
            institutionId, personId, () -> createOrReissue(institutionId, personId, name));
    return logged("PERSON", result);
  }

  @Override
  public CreateLocalAccountResult createAdministrator(UUID institutionId, String username) {
    CreateLocalAccountResult result =
        administrators.forUsername(
            institutionId,
            username,
            () ->
                administrators
                    .find(institutionId, username)
                    .map(existing -> reissueAdministrator(institutionId, existing))
                    .orElseGet(() -> createAdministratorAccount(institutionId, username)));
    return logged("ADMINISTRATIVE", result);
  }

  @Override
  public boolean createFirstAdministrator(UUID institutionId, String username, char[] password) {
    return createOnce(
        institutionId,
        username,
        password,
        hash -> administrators.create(institutionId, username, hash));
  }

  @Override
  public boolean createLoadTestAccount(UUID institutionId, String username, char[] password) {
    return createOnce(
        institutionId,
        username,
        password,
        hash -> administrators.createWithLastingPassword(institutionId, username, hash));
  }

  /** The identifier of the account only: never its user name or its temporary password. */
  private static CreateLocalAccountResult logged(String kind, CreateLocalAccountResult result) {
    var issued = result.issued();
    if (issued != null) {
      LOG.info(
          "Temporary password issued: kind={} status={} userId={}",
          kind,
          result.status(),
          issued.userId());
    } else if (result.status() == CreateLocalAccountResult.Status.CONFLICT) {
      LOG.warn("Local account not created: kind={} reason=CONFLICT", kind);
    }
    return result;
  }

  private boolean createOnce(
      UUID institutionId, String username, char[] password, Consumer<String> record) {
    if (!LocalUsername.read(username).filter(username::equals).isPresent()) {
      throw new IllegalArgumentException("A user name has small letters, then maybe a number");
    }
    if (!LocalPasswordPolicy.acceptable(password, username)) {
      throw new IllegalArgumentException(
          "The password needs 8 to 128 characters and must not contain the user name");
    }
    return administrators.forUsername(
        institutionId,
        username,
        () -> {
          if (administrators.find(institutionId, username).isPresent()) {
            return false;
          }
          record.accept(temporary.hash(password));
          return true;
        });
  }

  private CreateLocalAccountResult createOrReissue(
      UUID institutionId, UUID personId, PersonName name) {
    if (!people.existsInInstitution(institutionId, personId)) {
      return CreateLocalAccountResult.of(CreateLocalAccountResult.Status.PERSON_NOT_CONFIRMED);
    }
    Optional<LocalAccount> existing = accounts.find(institutionId, personId);
    if (existing.isEmpty()) {
      return createPersonAccount(institutionId, personId, name);
    }
    LocalAccount account = existing.orElseThrow();
    return account.temporaryPassword()
        ? reissue(institutionId, account)
        : CreateLocalAccountResult.of(CreateLocalAccountResult.Status.CONFLICT);
  }

  private CreateLocalAccountResult createPersonAccount(
      UUID institutionId, UUID personId, PersonName name) {
    String username =
        name.username(accounts.usernamesStartingWith(institutionId, name.usernameBase()));
    return temporary.issue(
        CreateLocalAccountResult.Status.CREATED,
        hash -> accounts.create(institutionId, personId, name, username, hash));
  }

  private CreateLocalAccountResult createAdministratorAccount(UUID institutionId, String username) {
    return temporary.issue(
        CreateLocalAccountResult.Status.CREATED,
        hash -> administrators.create(institutionId, username, hash));
  }

  /** The account of a person is never touched: its user name is simply taken. */
  private CreateLocalAccountResult reissueAdministrator(UUID institutionId, LocalAccount account) {
    if (!account.temporaryPassword()
        || !administrators.isAdministrative(institutionId, account.userId())) {
      return CreateLocalAccountResult.of(CreateLocalAccountResult.Status.CONFLICT);
    }
    return reissue(institutionId, account);
  }

  private CreateLocalAccountResult reissue(UUID institutionId, LocalAccount account) {
    return temporary.issue(
        CreateLocalAccountResult.Status.REISSUED,
        hash -> {
          accounts.renewTemporaryPassword(institutionId, account.userId(), hash);
          return account;
        });
  }
}

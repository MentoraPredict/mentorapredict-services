package ec.edu.mentora.idn.application.account;

import ec.edu.mentora.idn.application.port.in.account.CreateAdministratorUseCase;
import ec.edu.mentora.idn.application.port.in.account.CreateLocalAccountResult;
import ec.edu.mentora.idn.application.port.in.account.CreateLocalAccountResult.Status;
import ec.edu.mentora.idn.application.port.out.account.AdministratorStorePort;
import ec.edu.mentora.idn.application.port.out.account.LocalAccountStorePort;
import ec.edu.mentora.idn.domain.account.LocalAccount;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;

/** Gives an administrator a local account with a temporary password, answered once. */
@UseCase
public final class CreateAdministrator implements CreateAdministratorUseCase {
  private final AdministratorStorePort administrators;
  private final LocalAccountStorePort accounts;
  private final TemporaryCredentials temporary;

  public CreateAdministrator(
      AdministratorStorePort administrators,
      LocalAccountStorePort accounts,
      TemporaryCredentials temporary) {
    this.administrators = administrators;
    this.accounts = accounts;
    this.temporary = temporary;
  }

  @Override
  public CreateLocalAccountResult execute(UUID institutionId, String username) {
    return administrators.forUsername(
        institutionId,
        username,
        () ->
            administrators
                .find(institutionId, username)
                .map(existing -> reissue(institutionId, existing))
                .orElseGet(() -> create(institutionId, username)));
  }

  private CreateLocalAccountResult create(UUID institutionId, String username) {
    return temporary.issue(
        Status.CREATED, hash -> administrators.create(institutionId, username, hash));
  }

  /** The account of a person is never touched: its user name is simply taken. */
  private CreateLocalAccountResult reissue(UUID institutionId, LocalAccount account) {
    if (!account.temporaryPassword()
        || !administrators.isAdministrative(institutionId, account.userId())) {
      return CreateLocalAccountResult.of(Status.CONFLICT);
    }
    return temporary.issue(
        Status.REISSUED,
        hash -> {
          accounts.renewTemporaryPassword(institutionId, account.userId(), hash);
          return account;
        });
  }
}

package ec.edu.mentora.idn.application.account;

import ec.edu.mentora.idn.application.port.in.account.CreateFirstAdministratorUseCase;
import ec.edu.mentora.idn.application.port.out.account.AdministratorStorePort;
import ec.edu.mentora.idn.application.port.out.emergency.PasswordHashPort;
import ec.edu.mentora.idn.domain.account.LocalPasswordPolicy;
import ec.edu.mentora.idn.domain.account.LocalUsername;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;

/** Creates the first administrator once; later starts of the service change nothing. */
@UseCase
public final class CreateFirstAdministrator implements CreateFirstAdministratorUseCase {
  private final AdministratorStorePort administrators;
  private final PasswordHashPort hashes;

  public CreateFirstAdministrator(AdministratorStorePort administrators, PasswordHashPort hashes) {
    this.administrators = administrators;
    this.hashes = hashes;
  }

  @Override
  public boolean execute(UUID institutionId, String username, char[] password) {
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
          administrators.create(institutionId, username, hashes.hash(password));
          return true;
        });
  }
}

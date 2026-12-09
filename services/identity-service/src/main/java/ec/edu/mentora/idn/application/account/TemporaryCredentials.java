package ec.edu.mentora.idn.application.account;

import ec.edu.mentora.idn.application.port.in.account.CreateLocalAccountResult;
import ec.edu.mentora.idn.application.port.out.account.TemporaryPasswordPort;
import ec.edu.mentora.idn.application.port.out.emergency.PasswordHashPort;
import ec.edu.mentora.idn.domain.account.LocalAccount;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Arrays;
import java.util.function.Function;

/** Makes a temporary password, hands its hash to be recorded and answers the password once. */
@UseCase
public final class TemporaryCredentials {
  private final TemporaryPasswordPort passwords;
  private final PasswordHashPort hashes;

  public TemporaryCredentials(TemporaryPasswordPort passwords, PasswordHashPort hashes) {
    this.passwords = passwords;
    this.hashes = hashes;
  }

  CreateLocalAccountResult issue(
      CreateLocalAccountResult.Status status, Function<String, LocalAccount> recordHash) {
    char[] password = passwords.next();
    try {
      LocalAccount account = recordHash.apply(hashes.hash(password));
      return new CreateLocalAccountResult(
          status,
          new CreateLocalAccountResult.Issued(
              account.userId(), account.username(), new String(password)));
    } finally {
      Arrays.fill(password, '\0');
    }
  }
}

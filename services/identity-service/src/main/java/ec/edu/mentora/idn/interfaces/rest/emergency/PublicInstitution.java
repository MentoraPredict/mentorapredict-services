package ec.edu.mentora.idn.interfaces.rest.emergency;

import ec.edu.mentora.idn.application.port.out.provider.PasswordCredentials;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import java.util.function.Function;

/**
 * Runs a public request for the institution named in its path, with the password erased at the end.
 * Row-level security still limits everything to that institution.
 */
final class PublicInstitution {
  private PublicInstitution() {}

  static <T> T with(
      UUID institutionId,
      String username,
      String password,
      Function<PasswordCredentials, T> operation) {
    TenantContext.set(institutionId);
    try (PasswordCredentials credentials =
        new PasswordCredentials(username, password.toCharArray())) {
      return operation.apply(credentials);
    } finally {
      TenantContext.clear();
    }
  }
}

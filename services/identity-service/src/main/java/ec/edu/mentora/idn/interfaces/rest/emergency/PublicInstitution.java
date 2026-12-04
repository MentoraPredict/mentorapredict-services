package ec.edu.mentora.idn.interfaces.rest.emergency;

import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.idn.application.port.out.provider.PasswordCredentials;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import java.util.function.BiFunction;

/**
 * Runs a public request for the institution of this installation, with the password erased at the
 * end. Row-level security still limits everything to that institution.
 */
final class PublicInstitution {
  private PublicInstitution() {}

  static <T> T with(
      ReadInstallationUseCase installation,
      String username,
      String password,
      BiFunction<UUID, PasswordCredentials, T> operation) {
    UUID institutionId = identifier(installation);
    TenantContext.set(institutionId);
    try (PasswordCredentials credentials =
        new PasswordCredentials(username, password.toCharArray())) {
      return operation.apply(institutionId, credentials);
    } finally {
      TenantContext.clear();
    }
  }

  private static UUID identifier(ReadInstallationUseCase installation) {
    try {
      return installation.institutionId();
    } catch (IllegalStateException unavailable) {
      throw EmergencyRefusals.unavailable();
    }
  }
}

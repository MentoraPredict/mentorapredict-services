package ec.edu.mentora.idn.interfaces.rest.signin;

import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.stereotype.Component;

/**
 * Runs a public request for the institution of this installation. Row-level security still limits
 * everything to that institution.
 */
@Component
class InstallationScope {
  private final ReadInstallationUseCase installation;

  InstallationScope(ReadInstallationUseCase installation) {
    this.installation = installation;
  }

  <T> T run(Function<UUID, T> operation) {
    UUID institutionId = installation.institutionId();
    TenantContext.set(institutionId);
    try {
      return operation.apply(institutionId);
    } finally {
      TenantContext.clear();
    }
  }
}

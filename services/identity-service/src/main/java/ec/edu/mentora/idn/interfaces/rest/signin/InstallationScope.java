package ec.edu.mentora.idn.interfaces.rest.signin;

import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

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
    UUID institutionId = identifier();
    TenantContext.set(institutionId);
    try {
      return operation.apply(institutionId);
    } finally {
      TenantContext.clear();
    }
  }

  private UUID identifier() {
    try {
      return installation.institutionId();
    } catch (IllegalStateException unavailable) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
    }
  }
}

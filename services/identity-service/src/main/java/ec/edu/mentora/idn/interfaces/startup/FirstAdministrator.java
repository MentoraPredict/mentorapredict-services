package ec.edu.mentora.idn.interfaces.startup;

import ec.edu.mentora.idn.application.port.in.account.CreateFirstAdministratorUseCase;
import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Arrays;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Creates the first administrator when the service starts with a password for it. A problem is
 * logged and does not stop the service, which other people may be using.
 */
@Component
final class FirstAdministrator implements ApplicationRunner {
  private static final Logger LOG = LoggerFactory.getLogger(FirstAdministrator.class);

  private final ReadInstallationUseCase installation;
  private final CreateFirstAdministratorUseCase administrators;
  private final String username;
  private final String password;

  FirstAdministrator(
      ReadInstallationUseCase installation,
      CreateFirstAdministratorUseCase administrators,
      @Value("${mentora.first-administrator.username:}") String username,
      @Value("${mentora.first-administrator.password:}") String password) {
    this.installation = installation;
    this.administrators = administrators;
    this.username = username;
    this.password = password;
  }

  @Override
  public void run(ApplicationArguments arguments) {
    if (username.isBlank() || password.isBlank()) {
      return;
    }
    char[] chosen = password.toCharArray();
    try {
      UUID institution = installation.institutionId();
      TenantContext.set(institution);
      if (administrators.execute(institution, username, chosen)) {
        LOG.info("First administrator created: {}", username);
      }
    } catch (RuntimeException failure) {
      LOG.error("The first administrator was not created: {}", failure.getMessage());
    } finally {
      TenantContext.clear();
      Arrays.fill(chosen, '\0');
    }
  }
}

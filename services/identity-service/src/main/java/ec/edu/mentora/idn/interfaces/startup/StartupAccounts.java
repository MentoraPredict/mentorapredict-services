package ec.edu.mentora.idn.interfaces.startup;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.account.LocalAccountUseCase;
import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Arrays;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Creates the accounts the service is started with a password for: the first administrator and,
 * where the deployment asks for it, the account of the load tests. A problem is logged and does not
 * stop the service, which other people may be using.
 */
@Component
final class StartupAccounts implements ApplicationRunner {
  private static final Logger LOG = LoggerFactory.getLogger(StartupAccounts.class);

  private final ReadInstallationUseCase installation;
  private final LocalAccountUseCase accounts;
  private final Environment settings;

  StartupAccounts(
      ReadInstallationUseCase installation, LocalAccountUseCase accounts, Environment settings) {
    this.installation = installation;
    this.accounts = accounts;
    this.settings = settings;
  }

  @Override
  public void run(ApplicationArguments arguments) {
    create(
        "mentora.first-administrator", "First administrator", accounts::createFirstAdministrator);
    create(
        "mentora.load-test-account", "Account of the load tests", accounts::createLoadTestAccount);
  }

  private void create(String property, String what, Creation creation) {
    String username = settings.getProperty(property + ".username", "");
    String password = settings.getProperty(property + ".password", "");
    if (username.isBlank() || password.isBlank()) {
      return;
    }
    char[] chosen = password.toCharArray();
    try {
      UUID institution = installation.institutionId();
      TenantContext.set(institution);
      if (creation.create(institution, username, chosen)) {
        LOG.info("{} created", what);
      }
    } catch (IllegalArgumentException | ServiceUnavailableException failure) {
      // Messages written here, which name no account.
      LOG.error("{} not created: {}", what, failure.getMessage());
    } catch (RuntimeException failure) {
      // Any other message, such as one of the database, could repeat the user name.
      LOG.error("{} not created: {}", what, failure.getClass().getSimpleName());
    } finally {
      TenantContext.clear();
      Arrays.fill(chosen, '\0');
    }
  }

  @FunctionalInterface
  private interface Creation {
    boolean create(UUID institutionId, String username, char[] password);
  }
}

package ec.edu.mentora.idn.interfaces.startup;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.account.LinkFirstAdministratorUseCase;
import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.idn.domain.account.KeycloakAccount.FirstLinkOutcome;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Links the first administrator with the Keycloak account the installation names for it. Keycloak
 * may start after this service, so it tries again until there is nothing left to do.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class FirstAdministratorLink {
  private static final Logger LOG = LoggerFactory.getLogger(FirstAdministratorLink.class);

  private final ReadInstallationUseCase installation;
  private final LinkFirstAdministratorUseCase links;
  private final String username;
  private final String keycloakUsername;
  private boolean done;
  private boolean warned;

  FirstAdministratorLink(
      ReadInstallationUseCase installation,
      LinkFirstAdministratorUseCase links,
      @Value("${mentora.first-administrator.username:}") String username,
      @Value("${mentora.first-administrator.keycloak-username:}") String keycloakUsername) {
    this.installation = installation;
    this.links = links;
    this.username = username;
    this.keycloakUsername = keycloakUsername;
    this.done = username.isBlank() || keycloakUsername.isBlank();
  }

  @Scheduled(fixedDelayString = "${mentora.first-administrator.link-delay-ms:30000}")
  void link() {
    if (done) {
      return;
    }
    try {
      UUID institution = installation.institutionId();
      TenantContext.set(institution);
      FirstLinkOutcome outcome = links.execute(institution, username, keycloakUsername);
      done = outcome != FirstLinkOutcome.PENDING;
      if (outcome == FirstLinkOutcome.LINKED) {
        LOG.info("First administrator linked with its Keycloak account");
      }
    } catch (RuntimeException failure) {
      // Once: until Keycloak answers this repeats every few seconds.
      if (!warned) {
        warned = true;
        // Other messages may repeat the address asked, which names the account.
        LOG.warn(
            "The first administrator is not linked yet: {}",
            failure instanceof ServiceUnavailableException
                ? failure.getMessage()
                : failure.getClass().getSimpleName());
      }
    } finally {
      TenantContext.clear();
    }
  }
}

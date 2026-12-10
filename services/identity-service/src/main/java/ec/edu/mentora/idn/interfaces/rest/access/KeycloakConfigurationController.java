package ec.edu.mentora.idn.interfaces.rest.access;

import ec.edu.mentora.idn.application.port.in.access.KeycloakConfigurationUseCase;
import ec.edu.mentora.idn.domain.access.KeycloakConnection;
import ec.edu.mentora.idn.domain.access.KeycloakConnection.KeycloakCredentials;
import ec.edu.mentora.idn.interfaces.rest.SignedInUser;
import ec.edu.mentora.idn.interfaces.rest.api.KeycloakConfigurationApi;
import ec.edu.mentora.idn.interfaces.rest.model.KeycloakConfigurationChange;
import ec.edu.mentora.idn.interfaces.rest.model.KeycloakConfigurationView;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Objects;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter for the Keycloak of the institution; answers never contain its secret. */
@RestController
public class KeycloakConfigurationController implements KeycloakConfigurationApi {

  private final KeycloakConfigurationUseCase configuration;
  private final SignedInUser user;

  public KeycloakConfigurationController(
      KeycloakConfigurationUseCase configuration, SignedInUser user) {
    this.configuration = configuration;
    this.user = user;
  }

  @Override
  public ResponseEntity<KeycloakConfigurationView> readKeycloakConfiguration() {
    return configuration
        .read(TenantContext.require())
        .map(KeycloakConfigurationController::view)
        .map(view -> ResponseEntity.ok().header("Cache-Control", "no-store").body(view))
        .orElseGet(() -> ResponseEntity.notFound().build());
  }

  @Override
  public ResponseEntity<Void> testKeycloakConfiguration(KeycloakConfigurationChange change) {
    return KeycloakRefusals.answer(configuration.test(user.institutionId(), credentials(change)));
  }

  @Override
  public ResponseEntity<Void> saveKeycloakConfiguration(KeycloakConfigurationChange change) {
    return KeycloakRefusals.answer(
        configuration.save(
            user.institutionId(),
            credentials(change),
            Boolean.TRUE.equals(change.getConfirmAccountsThatStopWorking()),
            user.id()));
  }

  @Override
  public ResponseEntity<Void> restoreKeycloakConfiguration(Boolean confirmAccountsThatStopWorking) {
    return KeycloakRefusals.answer(
        configuration.restore(
            user.institutionId(), Boolean.TRUE.equals(confirmAccountsThatStopWorking), user.id()));
  }

  private static KeycloakCredentials credentials(KeycloakConfigurationChange change) {
    return new KeycloakCredentials(
        new KeycloakConnection(
            change.getBaseUrl(), change.getPublicUrl(), change.getRealm(), change.getClientId()),
        Objects.requireNonNullElse(change.getSecret(), ""));
  }

  private static KeycloakConfigurationView view(KeycloakConnection connection) {
    return new KeycloakConfigurationView(
        connection.baseUrl(), connection.publicUrl(), connection.realm(), connection.clientId());
  }
}

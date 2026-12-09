package ec.edu.mentora.idn.interfaces.rest.access;

import ec.edu.mentora.idn.application.port.in.access.ReadKeycloakConfigurationUseCase;
import ec.edu.mentora.idn.interfaces.rest.api.KeycloakConfigurationApi;
import ec.edu.mentora.idn.interfaces.rest.model.KeycloakConfigurationChange;
import ec.edu.mentora.idn.interfaces.rest.model.KeycloakConfigurationView;
import ec.edu.mentora.platform.tenant.TenantContext;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter for the Keycloak of the institution; answers never contain its secret. */
@RestController
public class KeycloakConfigurationController implements KeycloakConfigurationApi {
  private final ReadKeycloakConfigurationUseCase read;
  private final KeycloakConfigurationChanges changes;

  public KeycloakConfigurationController(
      ReadKeycloakConfigurationUseCase read, KeycloakConfigurationChanges changes) {
    this.read = read;
    this.changes = changes;
  }

  @Override
  public ResponseEntity<KeycloakConfigurationView> readKeycloakConfiguration() {
    return read.execute(TenantContext.require())
        .map(KeycloakConfigurationMapper::view)
        .map(view -> ResponseEntity.ok().header("Cache-Control", "no-store").body(view))
        .orElseGet(() -> ResponseEntity.notFound().build());
  }

  @Override
  public ResponseEntity<Void> testKeycloakConfiguration(KeycloakConfigurationChange change) {
    return changes.test(change);
  }

  @Override
  public ResponseEntity<Void> saveKeycloakConfiguration(KeycloakConfigurationChange change) {
    return changes.save(change);
  }

  @Override
  public ResponseEntity<Void> restoreKeycloakConfiguration(Boolean confirmAccountsThatStopWorking) {
    return changes.restore(Boolean.TRUE.equals(confirmAccountsThatStopWorking));
  }
}

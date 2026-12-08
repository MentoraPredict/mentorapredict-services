package ec.edu.mentora.idn.interfaces.rest.access;

import ec.edu.mentora.idn.application.port.in.access.RestoreKeycloakConfigurationUseCase;
import ec.edu.mentora.idn.application.port.in.access.SaveKeycloakConfigurationUseCase;
import ec.edu.mentora.idn.application.port.in.access.TestKeycloakConfigurationUseCase;
import ec.edu.mentora.idn.interfaces.rest.model.KeycloakConfigurationChange;
import ec.edu.mentora.platform.tenant.TenantContext;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/** The requests that change, or try to change, the configuration. */
@Component
class KeycloakConfigurationChanges {
  private final TestKeycloakConfigurationUseCase test;
  private final SaveKeycloakConfigurationUseCase save;
  private final RestoreKeycloakConfigurationUseCase restore;

  KeycloakConfigurationChanges(
      TestKeycloakConfigurationUseCase test,
      SaveKeycloakConfigurationUseCase save,
      RestoreKeycloakConfigurationUseCase restore) {
    this.test = test;
    this.save = save;
    this.restore = restore;
  }

  ResponseEntity<Void> test(KeycloakConfigurationChange change) {
    return KeycloakRefusals.answer(
        test.execute(TenantContext.require(), KeycloakConfigurationMapper.credentials(change)));
  }

  ResponseEntity<Void> save(KeycloakConfigurationChange change) {
    return KeycloakRefusals.answer(
        save.execute(
            TenantContext.require(),
            KeycloakConfigurationMapper.credentials(change),
            Boolean.TRUE.equals(change.getConfirmAccountsThatStopWorking())));
  }

  ResponseEntity<Void> restore(boolean confirmed) {
    return KeycloakRefusals.answer(restore.execute(TenantContext.require(), confirmed));
  }
}

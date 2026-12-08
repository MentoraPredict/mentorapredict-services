package ec.edu.mentora.idn.interfaces.rest.access;

import ec.edu.mentora.idn.application.port.in.access.RestoreKeycloakConfigurationUseCase;
import ec.edu.mentora.idn.application.port.in.access.SaveKeycloakConfigurationUseCase;
import ec.edu.mentora.idn.application.port.in.access.TestKeycloakConfigurationUseCase;
import ec.edu.mentora.idn.interfaces.rest.SignedInUser;
import ec.edu.mentora.idn.interfaces.rest.model.KeycloakConfigurationChange;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/** The requests that change, or try to change, the configuration. */
@Component
class KeycloakConfigurationChanges {
  private final TestKeycloakConfigurationUseCase test;
  private final SaveKeycloakConfigurationUseCase save;
  private final RestoreKeycloakConfigurationUseCase restore;

  private final SignedInUser user;

  KeycloakConfigurationChanges(
      TestKeycloakConfigurationUseCase test,
      SaveKeycloakConfigurationUseCase save,
      RestoreKeycloakConfigurationUseCase restore,
      SignedInUser user) {
    this.test = test;
    this.save = save;
    this.restore = restore;
    this.user = user;
  }

  ResponseEntity<Void> test(KeycloakConfigurationChange change) {
    return KeycloakRefusals.answer(
        test.execute(user.institutionId(), KeycloakConfigurationMapper.credentials(change)));
  }

  ResponseEntity<Void> save(KeycloakConfigurationChange change) {
    return KeycloakRefusals.answer(
        save.execute(
            user.institutionId(),
            KeycloakConfigurationMapper.credentials(change),
            Boolean.TRUE.equals(change.getConfirmAccountsThatStopWorking()),
            user.id()));
  }

  ResponseEntity<Void> restore(boolean confirmed) {
    return KeycloakRefusals.answer(restore.execute(user.institutionId(), confirmed, user.id()));
  }
}

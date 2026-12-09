package ec.edu.mentora.idn.application.access;

import ec.edu.mentora.idn.application.port.in.access.KeycloakChangeResult;
import ec.edu.mentora.idn.application.port.in.access.TestKeycloakConfigurationUseCase;
import ec.edu.mentora.idn.domain.access.KeycloakCredentials;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;

@UseCase
public final class TestKeycloakConfiguration implements TestKeycloakConfigurationUseCase {
  private final KeycloakProposals proposals;

  public TestKeycloakConfiguration(KeycloakProposals proposals) {
    this.proposals = proposals;
  }

  @Override
  public KeycloakChangeResult execute(UUID institutionId, KeycloakCredentials proposed) {
    return proposals
        .check(institutionId, proposed)
        .problem()
        .<KeycloakChangeResult>map(KeycloakChangeResult.Refused::new)
        .orElseGet(KeycloakChangeResult.Accepted::new);
  }
}

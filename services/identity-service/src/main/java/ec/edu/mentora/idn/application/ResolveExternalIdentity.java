package ec.edu.mentora.idn.application;

import ec.edu.mentora.idn.application.port.in.ResolveExternalIdentityUseCase;
import ec.edu.mentora.idn.application.port.out.UserIdentityStore;
import ec.edu.mentora.idn.domain.ExternalIdentity;
import java.util.Optional;
import java.util.UUID;

/** Looks the identity up. It never creates or links a user on its own. */
public final class ResolveExternalIdentity implements ResolveExternalIdentityUseCase {
  private final UserIdentityStore identities;

  public ResolveExternalIdentity(UserIdentityStore identities) {
    this.identities = identities;
  }

  @Override
  public Optional<UUID> execute(UUID institutionId, ExternalIdentity identity) {
    return identities.findUser(institutionId, identity);
  }
}

package ec.edu.mentora.idn.application.port.out.account;

import java.util.Optional;
import java.util.UUID;

/** Provisions or recovers a provider account dedicated to an institution and person. */
public interface AccountProvisioningPort {
  Optional<UUID> ensureAccount(UUID institutionId, UUID personId, String email);

  boolean matchesAccount(UUID institutionId, UUID personId, String email, UUID accountId);
}

package ec.edu.mentora.tenant.infrastructure.valkey;

import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import ec.edu.mentora.tenant.application.port.out.InstitutionStatePort;
import ec.edu.mentora.tenant.domain.institution.InstitutionStatus;
import io.lettuce.core.RedisException;
import java.util.UUID;

/**
 * Writes {@code institution:<tid>} with {@code ACTIVE} or {@code SUSPENDED}, as the authorization
 * state contract says. The key has no expiry; the service writes it again from time to time.
 */
public final class ValkeyInstitutionState implements InstitutionStatePort {
  static final String PREFIX = "mp:authz:v1:";

  private final ValkeyConnection valkey;

  public ValkeyInstitutionState(ValkeyConnection valkey) {
    this.valkey = valkey;
  }

  @Override
  public void publish(UUID institutionId, InstitutionStatus status) {
    try {
      // Resilience (circuit breaker): the write of the state of the institution.
      valkey.call(commands -> commands.set(PREFIX + "institution:" + institutionId, status.name()));
    } catch (RedisException unavailable) {
      throw new ServiceUnavailableException(
          "The institution state could not be written", unavailable);
    }
  }
}

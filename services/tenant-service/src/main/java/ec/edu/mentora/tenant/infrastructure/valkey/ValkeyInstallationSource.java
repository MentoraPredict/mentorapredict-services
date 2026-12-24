package ec.edu.mentora.tenant.infrastructure.valkey;

import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import ec.edu.mentora.tenant.application.port.out.InstallationSourcePort;
import io.lettuce.core.RedisException;
import java.util.Optional;
import java.util.UUID;

/**
 * Reads the identifier of the installation that identity-service writes (authorization state
 * contract).
 */
public final class ValkeyInstallationSource implements InstallationSourcePort {
  static final String KEY = ValkeyInstitutionState.PREFIX + "installation";

  private final ValkeyConnection valkey;

  public ValkeyInstallationSource(ValkeyConnection valkey) {
    this.valkey = valkey;
  }

  @Override
  public Optional<UUID> installationId() {
    Optional<String> text;
    try {
      // Resilience (circuit breaker): the read of the installation.
      text = Optional.ofNullable(valkey.call(commands -> commands.get(KEY)));
    } catch (RedisException unavailable) {
      throw new ServiceUnavailableException("The installation could not be read", unavailable);
    }
    return text.map(ValkeyInstallationSource::identifier);
  }

  private static UUID identifier(String text) {
    try {
      return UUID.fromString(text);
    } catch (IllegalArgumentException notAnId) {
      throw new ServiceUnavailableException("The installation in Valkey is not an identifier");
    }
  }
}

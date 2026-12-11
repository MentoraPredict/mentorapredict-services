package ec.edu.mentora.tenant.infrastructure.valkey;

import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import ec.edu.mentora.tenant.application.port.out.InstallationSourcePort;
import io.lettuce.core.RedisException;
import java.util.Optional;
import java.util.UUID;

/** Reads the identifier of the installation that identity-service writes (authorizer contract). */
public final class ValkeyInstallationSource implements InstallationSourcePort {
  static final String KEY = ValkeyInstitutionState.PREFIX + "installation";

  private final ValkeyConnection valkey;

  public ValkeyInstallationSource(ValkeyConnection valkey) {
    this.valkey = valkey;
  }

  @Override
  public Optional<UUID> installationId() {
    String text;
    try {
      text = valkey.get().sync().get(KEY);
    } catch (RedisException unavailable) {
      throw new ServiceUnavailableException("The installation could not be read", unavailable);
    }
    if (text == null) {
      return Optional.empty();
    }
    try {
      return Optional.of(UUID.fromString(text));
    } catch (IllegalArgumentException notAnId) {
      throw new ServiceUnavailableException("The installation in Valkey is not an identifier");
    }
  }
}

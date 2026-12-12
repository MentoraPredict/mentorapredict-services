package ec.edu.mentora.authz.application.port.out;

import java.util.Optional;

/** The API key of the usage plan of the installation. */
public interface UsageKeyPort {

  /** Empty when none is configured. */
  Optional<String> usageKey();
}

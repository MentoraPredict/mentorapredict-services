package ec.edu.mentora.idn.application.port.out;

import java.util.UUID;

/** Confirms an account through the configured identity provider. */
public interface AccountLookupPort {
  boolean exists(UUID accountId);
}

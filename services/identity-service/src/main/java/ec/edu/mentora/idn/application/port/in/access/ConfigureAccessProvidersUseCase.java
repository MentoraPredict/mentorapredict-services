package ec.edu.mentora.idn.application.port.in.access;

import ec.edu.mentora.idn.domain.access.AccessProviderChange;
import java.util.UUID;

/** Chooses which providers an institution offers and in which order. */
public interface ConfigureAccessProvidersUseCase {

  /**
   * The settings of the change name every provider once; their order is the order of the login
   * screen. Existing accounts are never touched.
   */
  ConfigureAccessProvidersResult execute(UUID institutionId, AccessProviderChange change);
}

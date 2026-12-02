package ec.edu.mentora.idn.application.port.in;

import ec.edu.mentora.idn.domain.ProviderSetting;
import java.util.List;
import java.util.UUID;

/** Chooses which providers an institution offers and in which order. */
public interface ConfigureAccessProvidersUseCase {

  /**
   * The settings name every provider once; their order is the order of the login screen. Existing
   * accounts are never touched.
   */
  ConfigureAccessProvidersResult execute(UUID institutionId, List<ProviderSetting> settings);
}

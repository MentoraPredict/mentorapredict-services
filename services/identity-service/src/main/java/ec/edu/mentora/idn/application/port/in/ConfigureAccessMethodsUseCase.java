package ec.edu.mentora.idn.application.port.in;

import ec.edu.mentora.idn.domain.AccessMethodSetting;
import java.util.List;
import java.util.UUID;

/** Enables or disables the access methods of an institution and fixes their order. */
public interface ConfigureAccessMethodsUseCase {
  /**
   * Replaces the whole configuration; the order of the list is the order of the login screen.
   * Existing accounts are never touched: the settings only decide what the screen offers.
   */
  ConfigureAccessMethodsResult execute(UUID institutionId, List<AccessMethodSetting> settings);
}

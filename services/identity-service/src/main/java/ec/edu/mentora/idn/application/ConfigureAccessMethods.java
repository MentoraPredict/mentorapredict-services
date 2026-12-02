package ec.edu.mentora.idn.application;

import static ec.edu.mentora.idn.application.port.in.ConfigureAccessMethodsResult.Status.INVALID;
import static ec.edu.mentora.idn.application.port.in.ConfigureAccessMethodsResult.Status.LAST_ACTIVE_METHOD;
import static ec.edu.mentora.idn.application.port.in.ConfigureAccessMethodsResult.Status.METHOD_UNAVAILABLE;
import static ec.edu.mentora.idn.application.port.in.ConfigureAccessMethodsResult.Status.SAVED;
import static ec.edu.mentora.idn.application.port.in.ConfigureAccessMethodsResult.Status.UNAVAILABLE;

import ec.edu.mentora.idn.application.port.in.ConfigureAccessMethodsResult;
import ec.edu.mentora.idn.application.port.in.ConfigureAccessMethodsUseCase;
import ec.edu.mentora.idn.application.port.out.AccessMethodAvailabilityPort;
import ec.edu.mentora.idn.application.port.out.AccessMethodStore;
import ec.edu.mentora.idn.domain.AccessMethodSetting;
import ec.edu.mentora.idn.domain.AccessMethods;
import java.util.List;
import java.util.UUID;

/**
 * Saves the methods of an institution if one stays enabled and every enabled method is available.
 * It only writes the settings: no account is created, changed or deleted.
 */
public final class ConfigureAccessMethods implements ConfigureAccessMethodsUseCase {
  private final AccessMethodStore store;
  private final AccessMethodAvailabilityPort availability;

  public ConfigureAccessMethods(
      AccessMethodStore store, AccessMethodAvailabilityPort availability) {
    this.store = store;
    this.availability = availability;
  }

  @Override
  public ConfigureAccessMethodsResult execute(
      UUID institutionId, List<AccessMethodSetting> settings) {
    AccessMethods requested;
    try {
      requested = new AccessMethods(settings);
    } catch (IllegalArgumentException invalid) {
      return new ConfigureAccessMethodsResult(INVALID);
    }
    try {
      return store.inTransaction(institutionId, () -> save(institutionId, requested));
    } catch (IllegalStateException unavailable) {
      return new ConfigureAccessMethodsResult(UNAVAILABLE);
    }
  }

  private ConfigureAccessMethodsResult save(UUID institutionId, AccessMethods requested) {
    if (!requested.hasActiveMethod()) {
      return new ConfigureAccessMethodsResult(LAST_ACTIVE_METHOD);
    }
    boolean enablesUnavailable =
        requested.settings().stream()
            .anyMatch(
                setting ->
                    setting.enabled() && !availability.isAvailable(institutionId, setting.type()));
    if (enablesUnavailable) {
      return new ConfigureAccessMethodsResult(METHOD_UNAVAILABLE);
    }
    store.save(institutionId, requested);
    return new ConfigureAccessMethodsResult(SAVED);
  }
}

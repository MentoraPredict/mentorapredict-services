package ec.edu.mentora.idn.application;

import ec.edu.mentora.idn.application.port.in.AccessMethodView;
import ec.edu.mentora.idn.application.port.in.ReadAccessMethodsUseCase;
import ec.edu.mentora.idn.application.port.out.AccessMethodAvailabilityPort;
import ec.edu.mentora.idn.application.port.out.AccessMethodStore;
import ec.edu.mentora.idn.domain.AccessMethods;
import java.util.List;
import java.util.UUID;

/** Shows the saved methods, or the initial ones, with what each institution can activate. */
public final class ReadAccessMethods implements ReadAccessMethodsUseCase {
  private final AccessMethodStore store;
  private final AccessMethodAvailabilityPort availability;

  public ReadAccessMethods(AccessMethodStore store, AccessMethodAvailabilityPort availability) {
    this.store = store;
    this.availability = availability;
  }

  @Override
  public List<AccessMethodView> execute(UUID institutionId) {
    AccessMethods methods = store.find(institutionId).orElseGet(AccessMethods::initial);
    return methods.settings().stream()
        .map(
            setting ->
                new AccessMethodView(
                    setting.type(),
                    setting.enabled(),
                    availability.isAvailable(institutionId, setting.type())))
        .toList();
  }
}

package ec.edu.mentora.idn.application.port.in;

import ec.edu.mentora.idn.domain.ProviderKind;
import java.util.UUID;

/** Adds a provider to an institution. Setting up its connection is a separate step. */
public interface AddAccessProviderUseCase {

  /** Adds the provider at the end of the list, not offered. */
  AddAccessProviderResult execute(UUID institutionId, ProviderKind kind, String name);
}

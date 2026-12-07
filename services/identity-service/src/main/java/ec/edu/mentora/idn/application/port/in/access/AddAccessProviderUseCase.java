package ec.edu.mentora.idn.application.port.in.access;

import ec.edu.mentora.idn.domain.access.ProviderKind;
import java.util.UUID;

/** Adds a provider to an institution. Setting up its connection is a separate step. */
public interface AddAccessProviderUseCase {

  /** Adds the provider at the end of the list, not offered. */
  AddAccessProviderResult execute(UUID institutionId, ProviderKind kind, String name);
}

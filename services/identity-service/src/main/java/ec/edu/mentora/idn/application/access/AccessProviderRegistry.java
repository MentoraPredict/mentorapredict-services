package ec.edu.mentora.idn.application.access;

import ec.edu.mentora.idn.application.port.out.provider.AccessProviderPort;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Finds the adapter that does one thing for one kind of provider. */
@UseCase
public final class AccessProviderRegistry {
  private final List<AccessProviderPort> adapters;

  public AccessProviderRegistry(List<AccessProviderPort> adapters) {
    this.adapters = List.copyOf(adapters);
  }

  /**
   * The adapter of that kind that implements the port, or empty when that kind cannot do it.
   *
   * @throws IllegalStateException when two adapters claim the same port for the same kind
   */
  public <T extends AccessProviderPort> Optional<T> find(ProviderKind kind, Class<T> port) {
    List<T> found = new ArrayList<>();
    for (AccessProviderPort adapter : adapters) {
      if (adapter.kind() == kind && port.isInstance(adapter)) {
        found.add(port.cast(adapter));
      }
    }
    if (found.size() > 1) {
      throw new IllegalStateException(
          "Two adapters implement " + port.getSimpleName() + " for " + kind);
    }
    return found.stream().findFirst();
  }
}

package ec.edu.mentora.idn.application.port.in;

import ec.edu.mentora.idn.domain.AccessProvider;
import java.util.Objects;

/** One provider as an administrator sees it. */
public record AccessProviderView(AccessProvider provider, boolean available) {
  public AccessProviderView {
    Objects.requireNonNull(provider, "provider");
  }
}

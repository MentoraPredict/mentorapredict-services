package ec.edu.mentora.idn.application.port.in.access;

import ec.edu.mentora.idn.domain.access.AccessProvider;
import java.util.Objects;

/** One provider as an administrator sees it. */
public record AccessProviderView(AccessProvider provider, boolean available) {
  public AccessProviderView {
    Objects.requireNonNull(provider, "provider");
  }
}

package ec.edu.mentora.idn.application.port.out.provider;

import java.net.URI;
import java.util.Objects;

/** The page of the provider where the person signs in. */
public record RedirectStart(URI location) {
  public RedirectStart {
    Objects.requireNonNull(location, "location");
  }
}

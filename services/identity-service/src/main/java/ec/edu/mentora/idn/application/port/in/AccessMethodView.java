package ec.edu.mentora.idn.application.port.in;

import ec.edu.mentora.idn.domain.AccessMethodType;
import java.util.Objects;

/** One access method as an administrator sees it. */
public record AccessMethodView(AccessMethodType type, boolean enabled, boolean available) {
  public AccessMethodView {
    Objects.requireNonNull(type, "type");
  }
}

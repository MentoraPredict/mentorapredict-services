package ec.edu.mentora.idn.domain;

import java.util.Objects;

/** Whether the login screen offers one access method. */
public record AccessMethodSetting(AccessMethodType type, boolean enabled) {
  public AccessMethodSetting {
    Objects.requireNonNull(type, "type");
  }
}

package ec.edu.mentora.idn.application.port.out;

import java.util.Objects;

/** Result of trying a connection. The detail is for an administrator and carries no secrets. */
public record ConnectionCheck(boolean successful, String detail) {
  public ConnectionCheck {
    Objects.requireNonNull(detail, "detail");
  }
}

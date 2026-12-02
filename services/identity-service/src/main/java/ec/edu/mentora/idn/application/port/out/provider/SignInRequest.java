package ec.edu.mentora.idn.application.port.out.provider;

import java.net.URI;
import java.util.Objects;

/** Where the provider has to send the person back, and the value that ties both steps. */
public record SignInRequest(URI returnTo, String state) {
  public SignInRequest {
    Objects.requireNonNull(returnTo, "returnTo");
    Objects.requireNonNull(state, "state");
  }
}

package ec.edu.mentora.idn.application.port.in.session;

import java.util.Map;
import java.util.Objects;

/**
 * What the person brought back from the provider and the address they came from. The parameters
 * carry one-time codes, so they are never printed.
 */
public record RedirectAnswer(String state, Map<String, String> parameters, String address) {
  public RedirectAnswer {
    Objects.requireNonNull(state, "state");
    parameters = Map.copyOf(parameters);
    Objects.requireNonNull(address, "address");
  }

  @Override
  public String toString() {
    return "RedirectAnswer[redacted]";
  }
}

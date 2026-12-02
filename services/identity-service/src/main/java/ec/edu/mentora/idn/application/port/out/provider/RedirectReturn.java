package ec.edu.mentora.idn.application.port.out.provider;

import java.util.Map;
import java.util.Objects;

/**
 * What came back from the provider, with the state sent at the start. The parameters carry one-time
 * codes or assertions, so they are never printed.
 */
public record RedirectReturn(String state, Map<String, String> parameters) {
  public RedirectReturn {
    Objects.requireNonNull(state, "state");
    parameters = Map.copyOf(parameters);
  }

  @Override
  public String toString() {
    return "RedirectReturn[redacted]";
  }
}

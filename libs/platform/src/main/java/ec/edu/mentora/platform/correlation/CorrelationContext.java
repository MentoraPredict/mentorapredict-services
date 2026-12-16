package ec.edu.mentora.platform.correlation;

import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Pattern;

public final class CorrelationContext {

  /** The HTTP header that carries the correlation id between services. */
  public static final String HEADER = "X-Correlation-Id";

  private static final Pattern ACCEPTED = Pattern.compile("[A-Za-z0-9._-]{1,64}");

  private static final ThreadLocal<String> CURRENT = new ThreadLocal<>();

  private CorrelationContext() {}

  /**
   * Tells whether a value that came from outside may be used as correlation id: at most 64 letters,
   * digits, dots, underscores or hyphens, so it can be written in a log or a header as it is.
   */
  public static boolean isValid(String correlationId) {
    return ACCEPTED.matcher(correlationId).matches();
  }

  public static void set(String correlationId) {
    CURRENT.set(correlationId);
  }

  public static Optional<String> current() {
    return Optional.ofNullable(CURRENT.get());
  }

  public static void clear() {
    CURRENT.remove();
  }

  public static <T> T callWith(String correlationId, Supplier<T> action) {
    String previous = CURRENT.get();
    CURRENT.set(correlationId);
    try {
      return action.get();
    } finally {
      if (previous == null) {
        CURRENT.remove();
      } else {
        CURRENT.set(previous);
      }
    }
  }
}

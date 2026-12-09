package ec.edu.mentora.idn.domain.history;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** One value that changed. Secrets are recorded without any value. */
public record FieldChange(String field, @Nullable String before, @Nullable String after) {

  /** A field whose value must never be written down. */
  public static FieldChange hidden(String field) {
    return new FieldChange(field, null, null);
  }

  public boolean differs() {
    return !Objects.equals(before, after);
  }
}

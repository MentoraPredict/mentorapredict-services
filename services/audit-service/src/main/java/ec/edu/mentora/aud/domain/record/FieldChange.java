package ec.edu.mentora.aud.domain.record;

import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * The change of one field. A personal field carries only the fingerprints of its old and new value;
 * a field that is not personal data, such as a role or a parameter, may carry the values.
 *
 * @param field the field that changed
 * @param beforeFingerprint HMAC-SHA-256 in hexadecimal of the old value
 * @param afterFingerprint HMAC-SHA-256 in hexadecimal of the new value
 * @param before the old value, only when it is not personal data
 * @param after the new value, only when it is not personal data
 */
public record FieldChange(
    String field,
    @Nullable String beforeFingerprint,
    @Nullable String afterFingerprint,
    @Nullable String before,
    @Nullable String after) {
  private static final Pattern FINGERPRINT = Pattern.compile("[0-9a-f]{64}");
  private static final int MAX_FIELD = 128;
  private static final int MAX_VALUE = 1024;

  public FieldChange {
    if (field.isBlank() || field.length() > MAX_FIELD) {
      throw new IllegalArgumentException("A changed field needs a name of up to 128 characters");
    }
    requireFingerprint(beforeFingerprint);
    requireFingerprint(afterFingerprint);
    requireShort(before);
    requireShort(after);
  }

  private static void requireFingerprint(@Nullable String value) {
    if (value != null && !FINGERPRINT.matcher(value).matches()) {
      throw new IllegalArgumentException("A fingerprint is 64 hexadecimal characters");
    }
  }

  private static void requireShort(@Nullable String value) {
    if (value != null && value.length() > MAX_VALUE) {
      throw new IllegalArgumentException("A value of a change has at most 1024 characters");
    }
  }
}

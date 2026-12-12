package ec.edu.mentora.aud.infrastructure.persistence;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

/** Cursors are the last value of the page, in text, so a client has nothing to interpret. */
final class Cursors {
  private Cursors() {}

  static String encode(String value) {
    return Base64.getUrlEncoder()
        .withoutPadding()
        .encodeToString(value.getBytes(StandardCharsets.UTF_8));
  }

  static long decodeNumber(String cursor) {
    try {
      return Long.parseLong(decode(cursor));
    } catch (NumberFormatException invalid) {
      throw new IllegalArgumentException("The cursor is not valid", invalid);
    }
  }

  static UUID decodeId(String cursor) {
    try {
      return UUID.fromString(decode(cursor));
    } catch (IllegalArgumentException invalid) {
      throw new IllegalArgumentException("The cursor is not valid", invalid);
    }
  }

  private static String decode(String cursor) {
    try {
      return new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
    } catch (IllegalArgumentException invalid) {
      throw new IllegalArgumentException("The cursor is not valid", invalid);
    }
  }
}

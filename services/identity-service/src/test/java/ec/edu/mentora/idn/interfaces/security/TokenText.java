package ec.edu.mentora.idn.interfaces.security;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** The encoding of the parts of a token. */
final class TokenText {

  private TokenText() {}

  static byte[] bytes(String text) {
    return text.getBytes(StandardCharsets.UTF_8);
  }

  static String encode(byte[] value) {
    return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
  }

  static String encode(String text) {
    return encode(bytes(text));
  }
}

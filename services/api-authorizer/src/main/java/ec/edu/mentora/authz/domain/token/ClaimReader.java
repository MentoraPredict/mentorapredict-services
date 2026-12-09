package ec.edu.mentora.authz.domain.token;

import ec.edu.mentora.authz.domain.decision.Reason;
import ec.edu.mentora.authz.domain.decision.RefusalException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/** Reads claims with the type the contract gives them; anything else refuses the token. */
final class ClaimReader {
  /** Lower case, the same form that identity-service accepts. */
  private static final Pattern UUID_TEXT =
      Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

  private final Map<String, Object> claims;

  ClaimReader(Map<String, Object> claims) {
    this.claims = claims;
  }

  boolean has(String name) {
    return claims.containsKey(name);
  }

  String text(String name) {
    if (claims.get(name) instanceof String text && !text.isEmpty()) {
      return text;
    }
    throw invalid();
  }

  String text(String name, Pattern form) {
    String text = text(name);
    if (form.matcher(text).matches()) {
      return text;
    }
    throw invalid();
  }

  UUID uuid(String name) {
    return UUID.fromString(text(name, UUID_TEXT));
  }

  long seconds(String name) {
    if (claims.get(name) instanceof Number number) {
      return number.longValue();
    }
    throw invalid();
  }

  void requireText(String name) {
    text(name);
  }

  void requireTexts(String name) {
    if (!(claims.get(name) instanceof List<?> items)
        || !items.stream().allMatch(item -> item instanceof String text && !text.isEmpty())) {
      throw invalid();
    }
  }

  /** The audience may be one text or a list of them. */
  void requireAudience(String audience) {
    Object value = claims.get("aud");
    boolean named =
        value instanceof List<?> items ? items.contains(audience) : audience.equals(value);
    if (!named) {
      throw invalid();
    }
  }

  private static RefusalException invalid() {
    return new RefusalException(Reason.INVALID_CLAIMS);
  }
}

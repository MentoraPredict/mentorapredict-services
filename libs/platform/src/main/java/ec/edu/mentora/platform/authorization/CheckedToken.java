package ec.edu.mentora.platform.authorization;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jwt.SignedJWT;
import java.text.ParseException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * The claim checks of the authorization state contract. They read the token as it was sent, because
 * the conversion of claims of Spring Security invents an {@code iat} that is missing. The signature
 * and the issuer are not checked here: the decoder of the service did that before.
 */
record CheckedToken(
    UUID subject,
    UUID institutionId,
    String sessionId,
    String tokenId,
    String keyId,
    long issuedAt) {

  private static final long CLOCK_DIFFERENCE = 60;
  private static final Pattern SESSION = Pattern.compile("[A-Za-z0-9._-]{1,128}");

  /** Lower case, the same form that identity-service accepts. */
  private static final Pattern UUID_TEXT =
      Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

  /**
   * The claims of a token that passes every check.
   *
   * @throws RefusedTokenException when one of them fails
   */
  static CheckedToken of(String token, String audience, Duration longestLifetime, Instant now) {
    SignedJWT signed = parse(token);
    String keyId = signed.getHeader().getKeyID();
    Map<String, Object> claims = signed.getPayload().toJSONObject();
    if (!JWSAlgorithm.RS256.equals(signed.getHeader().getAlgorithm())
        || keyId == null
        || claims == null) {
      throw invalid();
    }
    requireAudience(claims, audience);
    requireValidity(claims, longestLifetime.toSeconds(), now.getEpochSecond());
    requireTexts(claims, "roles");
    text(claims, "azp");
    text(claims, "idp");
    return new CheckedToken(
        uuid(claims, "sub"),
        uuid(claims, "tid"),
        matching(claims, "sid", SESSION),
        text(claims, "jti"),
        keyId,
        seconds(claims, "iat"));
  }

  private static SignedJWT parse(String token) {
    try {
      return SignedJWT.parse(token);
    } catch (ParseException unreadable) {
      throw invalid();
    }
  }

  /** The audience may be one text or a list of them. */
  private static void requireAudience(Map<String, Object> claims, String audience) {
    Object value = claims.get("aud");
    boolean named =
        value instanceof List<?> items ? items.contains(audience) : audience.equals(value);
    if (!named) {
      throw invalid();
    }
  }

  private static void requireValidity(Map<String, Object> claims, long longest, long now) {
    long issuedAt = seconds(claims, "iat");
    long expiresAt = seconds(claims, "exp");
    long startsAt =
        claims.containsKey("nbf") ? Math.max(issuedAt, seconds(claims, "nbf")) : issuedAt;
    boolean tooLong = expiresAt <= issuedAt || expiresAt - issuedAt > longest;
    boolean outside = now > expiresAt + CLOCK_DIFFERENCE || startsAt > now + CLOCK_DIFFERENCE;
    if (tooLong || outside) {
      throw new RefusedTokenException(TokenRefusal.OUTSIDE_VALIDITY);
    }
  }

  private static void requireTexts(Map<String, Object> claims, String name) {
    if (!(claims.get(name) instanceof List<?> items)
        || !items.stream().allMatch(item -> item instanceof String text && !text.isEmpty())) {
      throw invalid();
    }
  }

  private static String text(Map<String, Object> claims, String name) {
    if (claims.get(name) instanceof String text && !text.isEmpty()) {
      return text;
    }
    throw invalid();
  }

  private static String matching(Map<String, Object> claims, String name, Pattern form) {
    String text = text(claims, name);
    if (form.matcher(text).matches()) {
      return text;
    }
    throw invalid();
  }

  private static UUID uuid(Map<String, Object> claims, String name) {
    return UUID.fromString(matching(claims, name, UUID_TEXT));
  }

  private static long seconds(Map<String, Object> claims, String name) {
    if (claims.get(name) instanceof Number number) {
      return number.longValue();
    }
    throw invalid();
  }

  private static RefusedTokenException invalid() {
    return new RefusedTokenException(TokenRefusal.INVALID_CLAIMS);
  }
}

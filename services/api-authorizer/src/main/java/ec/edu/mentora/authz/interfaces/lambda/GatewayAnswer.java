package ec.edu.mentora.authz.interfaces.lambda;

import ec.edu.mentora.authz.domain.decision.Decision;
import ec.edu.mentora.authz.domain.token.AccessToken;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Turns a decision into what API Gateway understands. An allow or deny policy answers 200 or 403;
 * the error {@code Unauthorized} answers 401; any other error is an authorizer failure, which the
 * gateway answers as 503.
 */
final class GatewayAnswer {
  private static final System.Logger LOG = System.getLogger(GatewayAnswer.class.getName());

  private GatewayAnswer() {}

  static Map<String, Object> to(Decision decision, String method) {
    return switch (decision) {
      case Decision.Allowed allowed -> allow(allowed, method);
      case Decision.Refused refused -> refuse(refused, method);
    };
  }

  static IllegalStateException unavailable() {
    return new IllegalStateException("Unavailable");
  }

  private static Map<String, Object> allow(Decision.Allowed allowed, String method) {
    var token = allowed.token();
    Map<String, Object> answer = new HashMap<>(policy(token.subject().toString(), "Allow", method));
    answer.put("context", Map.of("tenantId", token.institutionId().toString()));
    answer.put("usageIdentifierKey", allowed.usageKey());
    return answer;
  }

  private static Map<String, Object> refuse(Decision.Refused refused, String method) {
    log(refused);
    return switch (refused.reason().status()) {
      case UNAUTHORIZED -> throw new IllegalStateException("Unauthorized");
      case FORBIDDEN -> {
        var token = Objects.requireNonNull(refused.token(), "a forbidden token was accepted");
        yield policy(token.subject().toString(), "Deny", method);
      }
      case UNAVAILABLE -> throw unavailable();
    };
  }

  private static Map<String, Object> policy(String principal, String effect, String method) {
    var statement = Map.of("Action", "execute-api:Invoke", "Effect", effect, "Resource", method);
    return Map.of(
        "principalId",
        principal,
        "policyDocument",
        Map.of("Version", "2012-10-17", "Statement", List.of(statement)));
  }

  /** The reason and what identifies the token; never the token, keys or personal data. */
  private static void log(Decision.Refused refused) {
    LOG.log(
        System.Logger.Level.INFO, "Refused: " + refused.reason() + identifiers(refused.token()));
  }

  private static String identifiers(@Nullable AccessToken token) {
    return token == null
        ? ""
        : " tid="
            + token.institutionId()
            + " kid="
            + plain(token.keyId())
            + " jti="
            + plain(token.tokenId());
  }

  private static String plain(String value) {
    return value.replaceAll("[^A-Za-z0-9._:-]", "_");
  }
}

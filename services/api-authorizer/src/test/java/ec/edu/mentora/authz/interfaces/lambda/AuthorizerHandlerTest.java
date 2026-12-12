package ec.edu.mentora.authz.interfaces.lambda;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.authz.domain.decision.Decision;
import ec.edu.mentora.authz.domain.decision.Reason;
import ec.edu.mentora.authz.domain.token.AccessToken;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AuthorizerHandlerTest {
  private static final String METHOD = "arn:aws:execute-api:region:account:api/qa/GET/v1/accounts";

  private final AccessToken token =
      new AccessToken(UUID.randomUUID(), UUID.randomUUID(), "session", "token", "key", 0);

  @Test
  void allowsTheInvokedMethodAndPassesTheInstitution() {
    var answer = handle(Decision.allowed(token, "plan-key"));

    assertThat(answer)
        .containsOnlyKeys("principalId", "policyDocument", "context", "usageIdentifierKey")
        .containsEntry("principalId", token.subject().toString())
        .containsEntry("policyDocument", document("Allow"))
        .containsEntry("context", Map.of("tenantId", token.institutionId().toString()))
        .containsEntry("usageIdentifierKey", "plan-key");
  }

  @Test
  void deniesAForbiddenRequest() {
    var answer = handle(Decision.refused(Reason.OTHER_INSTITUTION, token));

    assertThat(answer)
        .containsOnlyKeys("principalId", "policyDocument")
        .containsEntry("policyDocument", document("Deny"));
  }

  @ParameterizedTest
  @CsvSource({
    "NO_BEARER_TOKEN, Unauthorized",
    "REVOKED, Unauthorized",
    "STATE_UNAVAILABLE, Unavailable",
    "KEYS_UNAVAILABLE, Unavailable"
  })
  void failsWithTheMessageTheGatewayExpects(Reason reason, String message) {
    assertThatThrownBy(() -> handle(Decision.refused(reason, null)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage(message);
  }

  @Test
  void failsForAnEventWithoutTheMethod() {
    var handler = new AuthorizerHandler(header -> Decision.allowed(token, "plan-key"));

    assertThatThrownBy(() -> handler.handle(Map.of())).hasMessage("Unavailable");
  }

  private Map<String, Object> handle(Decision decision) {
    var handler =
        new AuthorizerHandler(
            header -> {
              assertThat(header).isEqualTo("Bearer a.b.c");
              return decision;
            });
    return handler.handle(Map.of("methodArn", METHOD, "authorizationToken", "Bearer a.b.c"));
  }

  private static Map<String, Object> document(String effect) {
    var statement = Map.of("Action", "execute-api:Invoke", "Effect", effect, "Resource", METHOD);
    return Map.of("Version", "2012-10-17", "Statement", List.of(statement));
  }
}

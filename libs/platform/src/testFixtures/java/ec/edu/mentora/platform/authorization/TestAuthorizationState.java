package ec.edu.mentora.platform.authorization;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * An authorization state store for tests, with what it answers chosen by the test, and tokens with
 * the claims the checks ask for. The tokens are not signed: the tests replace the decoder.
 */
public final class TestAuthorizationState implements AuthorizationStateStore {
  private static final UUID SUBJECT = UUID.fromString("0b7f6d3e-6a43-4f4b-8d8a-6f1c0e6d9a11");

  private volatile Supplier<AuthorizationState> answer = TestAuthorizationState::unreadable;

  @Override
  public AuthorizationState read(UUID institutionId, UUID subject, String sessionId) {
    return answer.get();
  }

  /** Nothing stored stops the tokens of this institution. */
  public void allows(UUID institutionId) {
    answer = () -> new AuthorizationState("1", institutionId.toString(), null, null, "ACTIVE");
  }

  /** The session of the token was ended. */
  public void sessionEnded(UUID institutionId) {
    answer = () -> new AuthorizationState("1", institutionId.toString(), null, "1", "ACTIVE");
  }

  public void unavailable() {
    answer = TestAuthorizationState::unreadable;
  }

  private static AuthorizationState unreadable() {
    throw new AuthorizationStateUnavailableException("No state in this test", null);
  }

  /** A token of a user of the institution, issued now, with every role of the institution. */
  public static String token(UUID institutionId) {
    long now = Instant.now().getEpochSecond();
    String claims =
        "{\"sub\":\"%s\",\"tid\":\"%s\",\"sid\":\"session-1\",\"jti\":\"token-1\",\"azp\":\"web\","
                .formatted(SUBJECT, institutionId)
            + "\"idp\":\"local\",\"roles\":[\"ADM\",\"AUT\"],\"aud\":[\"mentora-api\"],"
            + "\"iat\":%d,\"exp\":%d}".formatted(now, now + 300);
    return encoded("{\"alg\":\"RS256\",\"kid\":\"test\"}") + "." + encoded(claims) + ".c2ln";
  }

  private static String encoded(String json) {
    return Base64.getUrlEncoder()
        .withoutPadding()
        .encodeToString(json.getBytes(StandardCharsets.UTF_8));
  }
}

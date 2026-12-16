package ec.edu.mentora.platform.permission;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import ec.edu.mentora.platform.correlation.CorrelationContext;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CachedPermissionEvaluatorTest {

  private static final UUID TENANT = UUID.fromString("018f0000-0000-7000-8000-00000000000a");
  private static final UUID OTHER_TENANT = UUID.fromString("018f0000-0000-7000-8000-00000000000b");
  private static final UUID USER = UUID.fromString("018f0000-0000-7000-8000-000000000001");
  private static final UUID OTHER_USER = UUID.fromString("018f0000-0000-7000-8000-000000000002");
  private static final String GRADES =
      """
      {"version":"7f3c0a",
       "grants":[{"permission":"grd.grade.read","scopes":["c","t"]}],
       "denials":[{"permission":"grd.grade.create","scopes":["c"]}]}
      """;
  private static final String NOTHING = "{\"version\":\"0\",\"grants\":[],\"denials\":[]}";

  private final List<String> requests = new ArrayList<>();
  private final TestClock clock = new TestClock();
  private HttpServer server;
  private int status = 200;
  private String answer = GRADES;
  private Runnable beforeAnswer = () -> {};
  private String correlationId = "";
  private Optional<CachedPermissionEvaluator.Caller> caller = callerOf(TENANT, USER, "token-a");
  private CachedPermissionEvaluator permissions;

  @BeforeEach
  void startIdentity() throws IOException {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext("/", this::respond);
    server.start();
    permissions = evaluator(100);
  }

  @AfterEach
  void stopIdentity() {
    server.stop(0);
  }

  @Test
  void allowsWithTheScopesOfTheAnswerAndForwardsTheToken() {
    assertThat(permissions.allows("grd.grade.read")).isTrue();
    assertThat(permissions.has("grd.grade.read")).isTrue();
    assertThat(permissions.scopesOf("grd.grade.read")).containsExactlyInAnyOrder("c", "t");
    assertThat(permissions.allows("grd.grade.create")).isFalse();
    assertThat(permissions.scopesOf("grd.grade.create")).isEmpty();
    assertThat(requests).containsExactly("GET /v1/me/permissions Bearer token-a");
  }

  @Test
  void forwardsTheCorrelationIdOfTheRequest() {
    CorrelationContext.callWith("corr-7", () -> permissions.allows("grd.grade.read"));

    assertThat(correlationId).isEqualTo("corr-7");
  }

  @Test
  void stillAsksWhenTheCorrelationIdCouldNotBeSent() {
    boolean allowed =
        CorrelationContext.callWith("two\nlines", () -> permissions.allows("grd.grade.read"));

    assertThat(allowed).isTrue();
    assertThat(correlationId).isEqualTo("null");
  }

  @Test
  void doesNotAskAgainWhileTheAnswerIsFresh() {
    assertThat(permissions.allows("grd.grade.read")).isTrue();
    clock.advance(Duration.ofSeconds(59));

    assertThat(permissions.allows("grd.grade.read")).isTrue();
    assertThat(requests).hasSize(1);
  }

  @Test
  void asksAgainAfter60Seconds() {
    assertThat(permissions.allows("grd.grade.read")).isTrue();
    clock.advance(Duration.ofSeconds(60));
    answer = NOTHING;

    assertThat(permissions.allows("grd.grade.read")).isFalse();
    assertThat(requests).hasSize(2);
  }

  @Test
  void deniesWhenTheAnswerExpiredAndIdentityFails() {
    assertThat(permissions.allows("grd.grade.read")).isTrue();
    status = 503;
    assertThat(permissions.allows("grd.grade.read")).isTrue();

    clock.advance(Duration.ofSeconds(60));

    assertThat(permissions.allows("grd.grade.read")).isFalse();
    assertThat(permissions.scopesOf("grd.grade.read")).isEmpty();
  }

  @Test
  void deniesWhenNothingListensAtTheAddress() {
    server.stop(0);

    assertThat(permissions.allows("grd.grade.read")).isFalse();
  }

  @Test
  void deniesWhenIdentityIsTooSlow() {
    CountDownLatch released = new CountDownLatch(1);
    beforeAnswer = () -> await(released);
    try {
      assertThat(permissions.allows("grd.grade.read")).isFalse();
    } finally {
      released.countDown();
    }
  }

  @ParameterizedTest
  @ValueSource(ints = {204, 302, 401, 403, 404, 500})
  void deniesOnAnyOtherStatus(int other) {
    status = other;

    assertThat(permissions.allows("grd.grade.read")).isFalse();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "not json",
        "[]",
        "{}",
        "{\"grants\":{}}",
        "{\"grants\":[],\"denials\":{}}",
        "{\"grants\":[],\"denials\":[{\"scopes\":[\"i\"]}]}",
        "{\"grants\":[{\"scopes\":[\"i\"]}]}",
        "{\"grants\":[{\"permission\":\"grd.grade.read\"}]}",
        "{\"grants\":[{\"permission\":\"grd.grade.read\",\"scopes\":\"c\"}]}",
        "{\"grants\":[{\"permission\":\"grd.grade.read\",\"scopes\":[1]}]}",
        "{\"grants\":[{\"permission\":\"grd.grade.read\",\"scopes\":[\"c\"]},7]}",
        "{\"grants\":[{\"permission\":\"grd.grade.read\",\"scopes\":[\"c\"]}]"
      })
  void deniesOnAnUnreadableAnswerAndDoesNotRememberIt(String unreadable) {
    answer = unreadable;
    assertThat(permissions.allows("grd.grade.read")).isFalse();

    answer = GRADES;
    clock.advance(CachedPermissionEvaluator.FAILURE_TIME_TO_LIVE);

    assertThat(permissions.allows("grd.grade.read")).isTrue();
  }

  @Test
  void remembersAFailureBrieflyAndOnlyForTheTokenThatMetIt() {
    status = 503;
    assertThat(permissions.allows("grd.grade.read")).isFalse();
    assertThat(permissions.allows("grd.grade.read")).isFalse();
    // One query, with its second attempt.
    assertThat(requests).hasSize(2);
    status = 200;

    caller = callerOf(TENANT, USER, "token-new");

    assertThat(permissions.allows("grd.grade.read")).isTrue();
    assertThat(requests).hasSize(3);
  }

  @Test
  void neverSharesAnAnswerBetweenIssuers() {
    assertThat(permissions.allows("grd.grade.read")).isTrue();
    answer = NOTHING;

    caller =
        Optional.of(
            new CachedPermissionEvaluator.Caller(
                "https://keycloak", TENANT.toString(), USER.toString(), "token-k"));

    assertThat(permissions.allows("grd.grade.read")).isFalse();
    assertThat(requests).hasSize(2);
  }

  @Test
  void aGrantWithoutScopesGrantsNothing() {
    answer = "{\"grants\":[{\"permission\":\"grd.grade.read\",\"scopes\":[]}]}";

    assertThat(permissions.allows("grd.grade.read")).isFalse();
  }

  @Test
  void tellsWhatIsDeniedToTheUser() {
    assertThat(permissions.denies("grd.grade.create")).isTrue();
    assertThat(permissions.denies("grd.grade.read")).isFalse();
    assertThat(permissions.denies("aud.log.read")).isFalse();
    assertThat(requests).hasSize(1);
  }

  @Test
  void everythingIsDeniedWhileThatCannotBeKnown() {
    status = 503;
    assertThat(permissions.denies("grd.grade.read")).isTrue();
    assertThat(permissions.denies("grd.grade.read")).isTrue();

    caller = Optional.empty();

    assertThat(permissions.denies("grd.grade.read")).isTrue();
    assertThat(requests).hasSize(2);
  }

  @Test
  void deniesWithoutAUserAndDoesNotAsk() {
    assertThat(permissions.allows("grd.grade.read")).isTrue();
    caller = Optional.empty();

    assertThat(permissions.allows("grd.grade.read")).isFalse();
    assertThat(permissions.scopesOf("grd.grade.read")).isEmpty();
    assertThat(requests).hasSize(1);
  }

  @Test
  void neverSharesAnAnswerBetweenInstitutionsOrUsers() {
    assertThat(permissions.allows("grd.grade.read")).isTrue();
    answer = NOTHING;

    caller = callerOf(OTHER_TENANT, USER, "token-b");
    assertThat(permissions.allows("grd.grade.read")).isFalse();
    caller = callerOf(TENANT, OTHER_USER, "token-c");
    assertThat(permissions.allows("grd.grade.read")).isFalse();
    caller = callerOf(TENANT, USER, "token-a");
    assertThat(permissions.allows("grd.grade.read")).isTrue();

    assertThat(requests).hasSize(3);
  }

  @Test
  void asksAgainForTheEvictedUserOnly() {
    assertThat(permissions.allows("grd.grade.read")).isTrue();
    caller = callerOf(TENANT, OTHER_USER, "token-c");
    assertThat(permissions.allows("grd.grade.read")).isTrue();
    answer = NOTHING;

    permissions.evict(TENANT, USER);

    assertThat(permissions.allows("grd.grade.read")).isTrue();
    caller = callerOf(TENANT, USER, "token-a");
    assertThat(permissions.allows("grd.grade.read")).isFalse();
    assertThat(requests).hasSize(3);
  }

  @Test
  void asksAgainAfterAFullClear() {
    assertThat(permissions.allows("grd.grade.read")).isTrue();
    answer = NOTHING;

    permissions.evictAll();

    assertThat(permissions.allows("grd.grade.read")).isFalse();
  }

  @Test
  void doesNotRememberAnAnswerThatAnEvictionOvertook() {
    beforeAnswer = permissions::evictAll;
    assertThat(permissions.allows("grd.grade.read")).isTrue();
    beforeAnswer = () -> {};

    assertThat(permissions.allows("grd.grade.read")).isTrue();
    assertThat(requests).hasSize(2);
  }

  @Test
  void dropsTheLeastUsedUserWhenFull() {
    permissions = evaluator(1);
    assertThat(permissions.allows("grd.grade.read")).isTrue();
    caller = callerOf(TENANT, OTHER_USER, "token-c");
    assertThat(permissions.allows("grd.grade.read")).isTrue();
    caller = callerOf(TENANT, USER, "token-a");

    assertThat(permissions.allows("grd.grade.read")).isTrue();
    assertThat(requests).hasSize(3);
  }

  @Test
  void neverShowsTheToken() {
    assertThat(caller.orElseThrow().toString()).doesNotContain("token-a");
  }

  private CachedPermissionEvaluator evaluator(int maximumUsers) {
    String address = "http://localhost:" + server.getAddress().getPort() + "/";
    return new CachedPermissionEvaluator(
        new IdentityPermissionsClient(address), () -> caller, clock, maximumUsers);
  }

  private void respond(HttpExchange exchange) throws IOException {
    requests.add(
        exchange.getRequestMethod()
            + " "
            + exchange.getRequestURI().getPath()
            + " "
            + exchange.getRequestHeaders().getFirst("Authorization"));
    correlationId =
        String.valueOf(exchange.getRequestHeaders().getFirst(CorrelationContext.HEADER));
    beforeAnswer.run();
    byte[] body = answer.getBytes(StandardCharsets.UTF_8);
    // -1 says that there is no body.
    boolean empty = status == 204 || body.length == 0;
    exchange.sendResponseHeaders(status, empty ? -1 : body.length);
    if (!empty) {
      exchange.getResponseBody().write(body);
    }
    exchange.close();
  }

  private static void await(CountDownLatch released) {
    try {
      // Longer than the client waits, and bounded so a failure never hangs the build.
      assertThat(released.await(10, TimeUnit.SECONDS)).isTrue();
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }
  }

  private static Optional<CachedPermissionEvaluator.Caller> callerOf(
      UUID tenantId, UUID userId, String token) {
    return Optional.of(
        new CachedPermissionEvaluator.Caller(
            "https://identity", tenantId.toString(), userId.toString(), token));
  }

  /** A clock that only moves when the test says so. */
  private static final class TestClock extends Clock {
    private Instant now = Instant.parse("2026-12-13T12:00:00Z");

    void advance(Duration time) {
      now = now.plus(time);
    }

    @Override
    public Instant instant() {
      return now;
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }
  }
}

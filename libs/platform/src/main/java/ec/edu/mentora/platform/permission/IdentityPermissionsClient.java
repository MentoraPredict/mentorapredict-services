package ec.edu.mentora.platform.permission;

import ec.edu.mentora.platform.correlation.CorrelationContext;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Asks identity-service for the effective permissions of the user of one token, with {@code GET
 * /v1/me/permissions}. Anything but a complete, readable answer in time gives nothing. A failure of
 * the service (no connection, no answer in time, 5xx) is tried once more, and after several of them
 * the service is left alone for a while, which also gives nothing. The token only goes in the
 * header of that request: it is never logged and redirects are not followed.
 */
final class IdentityPermissionsClient {

  private static final System.Logger LOG =
      System.getLogger(IdentityPermissionsClient.class.getName());
  // Resilience (timeout): 1 s to connect and 2 s for the whole answer, on each attempt.
  private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(1);
  private static final Duration ANSWER_TIMEOUT = Duration.ofSeconds(2);
  private static final int ATTEMPTS = 2;
  private static final Duration PAUSE_BETWEEN_ATTEMPTS = Duration.ofMillis(100);
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final URI address;
  private final HttpClient http =
      HttpClient.newBuilder()
          .connectTimeout(CONNECT_TIMEOUT)
          .followRedirects(HttpClient.Redirect.NEVER)
          .build();

  // Resilience (retry): the query only reads, so a failure of the service is tried once more.
  private final Retry retry =
      Retry.of(
          "identity-permissions",
          RetryConfig.<HttpResponse<String>>custom()
              .maxAttempts(ATTEMPTS)
              .waitDuration(PAUSE_BETWEEN_ATTEMPTS)
              .retryExceptions(ExecutionException.class, TimeoutException.class)
              .retryOnResult(IdentityPermissionsClient::isServerError)
              .build());

  // Resilience (circuit breaker): opens when half of the last 10 queries (5 at least) failed, for
  // 10 s; then 2 queries try it. Only failures of the service count, not a 401, 403 or 404.
  private final CircuitBreaker breaker =
      CircuitBreaker.of(
          "identity-permissions",
          CircuitBreakerConfig.custom()
              .slidingWindowSize(10)
              .minimumNumberOfCalls(5)
              .failureRateThreshold(50)
              .waitDurationInOpenState(Duration.ofSeconds(10))
              .permittedNumberOfCallsInHalfOpenState(2)
              .recordExceptions(ExecutionException.class, TimeoutException.class)
              .recordResult(IdentityPermissionsClient::isServerError)
              .build());

  /**
   * @throws IllegalStateException when the address is not an http or https URL
   */
  IdentityPermissionsClient(String identityUrl) {
    this.address = permissionsAddress(identityUrl);
  }

  /** The permissions of the user, or empty when they cannot be known. */
  Optional<Permissions> permissionsOf(String token) {
    return answerTo(token).flatMap(IdentityPermissionsClient::read);
  }

  private static URI permissionsAddress(String identityUrl) {
    URI address = URI.create(withoutTrailingSlashes(identityUrl.strip()) + "/v1/me/permissions");
    String scheme = address.getScheme();
    boolean web = "http".equals(scheme) || "https".equals(scheme);
    if (!web || address.getHost() == null) {
      throw new IllegalStateException(
          "mentora.permissions.identity-url must be an http or https URL");
    }
    return address;
  }

  // A loop and not a regular expression, which would backtrack over a long run of slashes.
  private static String withoutTrailingSlashes(String url) {
    int end = url.length();
    while (end > 0 && url.charAt(end - 1) == '/') {
      end--;
    }
    return url.substring(0, end);
  }

  private Optional<String> answerTo(String token) {
    try {
      HttpRequest.Builder request =
          HttpRequest.newBuilder(address)
              .header("Authorization", "Bearer " + token)
              .header("Accept", "application/json")
              .GET();
      // An id set from somewhere else, such as an event, could not be written in a header.
      CorrelationContext.current()
          .filter(CorrelationContext::isValid)
          .ifPresent(id -> request.header(CorrelationContext.HEADER, id));
      HttpResponse<String> response = send(request.build());
      if (response.statusCode() == 200) {
        return Optional.of(response.body());
      }
      warn("status " + response.statusCode());
    } catch (CallNotPermittedException open) {
      warn("circuit breaker open");
    } catch (ExecutionException | TimeoutException | IllegalArgumentException failure) {
      // Only the kind of failure: its message could repeat the token.
      warn(failure.getClass().getSimpleName());
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }
    return Optional.empty();
  }

  /** The circuit breaker sees one query, with its attempts inside. */
  private HttpResponse<String> send(HttpRequest request)
      throws ExecutionException, TimeoutException, InterruptedException {
    try {
      // Resilience (circuit breaker): around the query, its attempts included.
      // Resilience (retry): inside the breaker, so an open circuit is not retried.
      return breaker.executeCallable(Retry.decorateCallable(retry, () -> exchange(request)));
    } catch (ExecutionException | TimeoutException | InterruptedException | RuntimeException e) {
      throw e;
    } catch (Exception impossible) {
      // Callable declares any exception; the exchange only throws the ones above.
      throw new IllegalStateException(impossible);
    }
  }

  private HttpResponse<String> exchange(HttpRequest request)
      throws ExecutionException, TimeoutException, InterruptedException {
    CompletableFuture<HttpResponse<String>> exchange =
        http.sendAsync(request, HttpResponse.BodyHandlers.ofString());
    try {
      // Resilience (timeout): bounds the whole exchange, the body included.
      return exchange.get(ANSWER_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
    } finally {
      // Does nothing to an exchange that already ended.
      exchange.cancel(true);
    }
  }

  private static boolean isServerError(Object answer) {
    return answer instanceof HttpResponse<?> response && response.statusCode() >= 500;
  }

  private static Optional<Permissions> read(String body) {
    try {
      JsonNode answer = JSON.readTree(body);
      JsonNode grants = answer.path("grants");
      JsonNode denials = answer.path("denials");
      if (!grants.isArray() || (!denials.isMissingNode() && !denials.isArray())) {
        return unreadable();
      }
      Set<String> denied = new HashSet<>();
      for (JsonNode denial : denials) {
        if (!isGrant(denial)) {
          return unreadable();
        }
        denied.add(denial.path("permission").stringValue());
      }
      Map<String, Set<String>> read = new HashMap<>();
      for (JsonNode grant : grants) {
        if (!isGrant(grant)) {
          return unreadable();
        }
        String permission = grant.path("permission").stringValue();
        // A grant without scopes reaches no record, so it adds nothing.
        for (JsonNode scope : grant.path("scopes")) {
          read.computeIfAbsent(permission, key -> new HashSet<>()).add(scope.stringValue());
        }
      }
      read.replaceAll((permission, scopes) -> Set.copyOf(scopes));
      return Optional.of(new Permissions(Map.copyOf(read), Set.copyOf(denied)));
    } catch (JacksonException malformed) {
      return unreadable();
    }
  }

  private static boolean isGrant(JsonNode grant) {
    JsonNode scopes = grant.path("scopes");
    return isText(grant.path("permission"))
        && scopes.isArray()
        && scopes.valueStream().allMatch(IdentityPermissionsClient::isText);
  }

  private static boolean isText(JsonNode node) {
    return node.isString() && !node.stringValue().isBlank();
  }

  private static Optional<Permissions> unreadable() {
    warn("unreadable answer");
    return Optional.empty();
  }

  private static void warn(String reason) {
    LOG.log(
        System.Logger.Level.WARNING,
        "Permissions could not be read from identity-service: {0}",
        reason);
  }

  /** The scopes of each granted permission, and the permissions something was denied of. */
  record Permissions(Map<String, Set<String>> grants, Set<String> denied) {}
}

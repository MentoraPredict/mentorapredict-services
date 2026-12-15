package ec.edu.mentora.platform.permission;

import ec.edu.mentora.platform.correlation.CorrelationContext;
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
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Asks identity-service for the effective permissions of the user of one token, with {@code GET
 * /v1/me/permissions}. Anything but a complete, readable answer in time gives nothing. The token
 * only goes in the header of that request: it is never logged and redirects are not followed.
 */
final class IdentityPermissionsClient {

  private static final System.Logger LOG =
      System.getLogger(IdentityPermissionsClient.class.getName());
  private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(1);
  private static final Duration ANSWER_TIMEOUT = Duration.ofSeconds(2);
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final URI address;
  private final HttpClient http =
      HttpClient.newBuilder()
          .connectTimeout(CONNECT_TIMEOUT)
          .followRedirects(HttpClient.Redirect.NEVER)
          .build();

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
    URI address = URI.create(identityUrl.strip().replaceAll("/+$", "") + "/v1/me/permissions");
    String scheme = address.getScheme();
    boolean web = "http".equals(scheme) || "https".equals(scheme);
    if (!web || address.getHost() == null) {
      throw new IllegalStateException(
          "mentora.permissions.identity-url must be an http or https URL");
    }
    return address;
  }

  private Optional<String> answerTo(String token) {
    CompletableFuture<HttpResponse<String>> exchange = null;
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
      exchange = http.sendAsync(request.build(), HttpResponse.BodyHandlers.ofString());
      // Bounds the whole exchange, the body included.
      HttpResponse<String> response =
          exchange.get(ANSWER_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
      if (response.statusCode() == 200) {
        return Optional.of(response.body());
      }
      warn("status " + response.statusCode());
    } catch (ExecutionException | TimeoutException | IllegalArgumentException failure) {
      // Only the kind of failure: its message could repeat the token.
      warn(failure.getClass().getSimpleName());
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    } finally {
      cancel(exchange);
    }
    return Optional.empty();
  }

  private static void cancel(@Nullable CompletableFuture<?> exchange) {
    if (exchange != null) {
      // Does nothing to an exchange that already ended.
      exchange.cancel(true);
    }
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

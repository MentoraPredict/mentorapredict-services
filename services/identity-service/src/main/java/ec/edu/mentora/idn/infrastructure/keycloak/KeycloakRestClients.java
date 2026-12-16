package ec.edu.mentora.idn.infrastructure.keycloak;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import java.io.IOException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.concurrent.Callable;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * HTTP client for Keycloak with bounded waits and without following redirects. Every call goes
 * through the circuit breaker of its Keycloak, and a read is tried twice. No connection, no answer
 * in time and a 5xx are failures; any other status is an answer. While a circuit is open a call
 * fails as if Keycloak could not be reached, which the callers already handle.
 */
final class KeycloakRestClients {
  // Resilience (timeout): 2 s to connect and 5 s for each answer.
  private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
  private static final Duration READ_TIMEOUT = Duration.ofSeconds(5);

  // Resilience (retry): only for GET, which only reads. A POST, PUT or DELETE is sent once, so that
  // nothing is ever created, changed or deleted twice.
  private static final Retry READ_RETRY =
      Retry.of(
          "keycloak-read",
          RetryConfig.<ClientHttpResponse>custom()
              .maxAttempts(2)
              .waitDuration(Duration.ofMillis(200))
              .retryExceptions(IOException.class)
              .retryOnResult(KeycloakRestClients::isServerError)
              .consumeResultBeforeRetryAttempt((attempt, response) -> response.close())
              .build());

  // Resilience (circuit breaker): one for each Keycloak address, so a wrong address that an
  // administrator tries does not cut the calls to the one in use. It opens when half of the last 10
  // calls (5 at least) failed, for 10 s; then 2 calls try it. A 401, 403, 404 or 409 does not
  // count.
  private static final CircuitBreakerRegistry BREAKERS =
      CircuitBreakerRegistry.of(
          CircuitBreakerConfig.custom()
              .slidingWindowSize(10)
              .minimumNumberOfCalls(5)
              .failureRateThreshold(50)
              .waitDurationInOpenState(Duration.ofSeconds(10))
              .permittedNumberOfCallsInHalfOpenState(2)
              .recordExceptions(IOException.class)
              .recordResult(KeycloakRestClients::isServerError)
              .build());

  private KeycloakRestClients() {}

  static RestClient create(KeycloakSettings settings) {
    HttpClient http =
        HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(http);
    // Resilience (timeout): of each answer.
    requests.setReadTimeout(READ_TIMEOUT);
    CircuitBreaker breaker = BREAKERS.circuitBreaker(settings.baseUrl().toString());
    return RestClient.builder()
        .requestFactory(requests)
        .requestInterceptor(
            (request, body, execution) -> guarded(breaker, request, body, execution))
        .baseUrl(settings.baseUrl().toString())
        .build();
  }

  private static ClientHttpResponse guarded(
      CircuitBreaker breaker,
      HttpRequest request,
      byte[] body,
      ClientHttpRequestExecution execution)
      throws IOException {
    Callable<ClientHttpResponse> call = () -> execution.execute(request, body);
    if (HttpMethod.GET.equals(request.getMethod())) {
      // Resilience (retry): a read query.
      call = Retry.decorateCallable(READ_RETRY, call);
    }
    try {
      // Resilience (circuit breaker): every call to Keycloak.
      return breaker.executeCallable(call);
    } catch (CallNotPermittedException open) {
      // RestClient turns it into the exception of a Keycloak that cannot be reached.
      throw new IOException("Keycloak calls are paused: the circuit breaker is open", open);
    } catch (IOException | RuntimeException failure) {
      throw failure;
    } catch (Exception impossible) {
      // Callable declares any exception; the request only throws the ones above.
      throw new IllegalStateException(impossible);
    }
  }

  private static boolean isServerError(Object answer) {
    try {
      return answer instanceof ClientHttpResponse response
          && response.getStatusCode().is5xxServerError();
    } catch (IOException unreadable) {
      return true;
    }
  }
}

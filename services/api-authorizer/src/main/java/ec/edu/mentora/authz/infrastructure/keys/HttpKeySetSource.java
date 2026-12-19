package ec.edu.mentora.authz.infrastructure.keys;

import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Downloads a key set. It does not follow redirects, gives up after a moment and tries once more
 * when the issuer fails: no connection, no answer in time or a 5xx.
 */
final class HttpKeySetSource implements KeySetSource {
  // Resilience (timeout): 1 s to connect and 1.5 s for the whole answer, on each attempt, so both
  // attempts take about 3.1 s at most. The API Gateway waits 10 s for the authorizer.
  private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(1);
  private static final Duration ANSWER_TIMEOUT = Duration.ofMillis(1500);

  // Resilience (retry): 2 attempts, 100 ms apart. A download only reads.
  private final Retry retry =
      Retry.of(
          "key-set",
          RetryConfig.<HttpResponse<String>>custom()
              .maxAttempts(2)
              .waitDuration(Duration.ofMillis(100))
              .retryExceptions(IOException.class)
              .retryOnResult(answer -> answer.statusCode() >= 500)
              .build());

  // Resilience (timeout): of the connection.
  private final HttpClient client = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build();

  @Override
  public String download(URI address) throws IOException {
    var answer = withRetry(HttpRequest.newBuilder(address).GET().build());
    if (answer.statusCode() != 200) {
      throw new IOException("The key set answered " + answer.statusCode());
    }
    return answer.body();
  }

  private HttpResponse<String> withRetry(HttpRequest request) throws IOException {
    try {
      // Resilience (retry): the download of the key set.
      return retry.executeCallable(() -> exchange(request));
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new InterruptedIOException("The download of a key set was interrupted");
    } catch (IOException | RuntimeException failure) {
      throw failure;
    } catch (Exception impossible) {
      // Callable declares any exception; the exchange only throws the ones above.
      throw new IllegalStateException(impossible);
    }
  }

  private HttpResponse<String> exchange(HttpRequest request)
      throws IOException, InterruptedException {
    var exchange = client.sendAsync(request, HttpResponse.BodyHandlers.ofString());
    try {
      // Resilience (timeout): bounds the whole exchange, the body included.
      return exchange.get(ANSWER_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
    } catch (ExecutionException | TimeoutException failure) {
      throw new IOException("The key set could not be downloaded", failure);
    } finally {
      // Does nothing to an exchange that already ended.
      exchange.cancel(true);
    }
  }
}

package ec.edu.mentora.authz.infrastructure.keys;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** Downloads a key set. It does not follow redirects and gives up after a few seconds. */
final class HttpKeySetSource implements KeySetSource {
  private final HttpClient client =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();

  @Override
  public String download(URI address) throws IOException {
    var request = HttpRequest.newBuilder(address).timeout(Duration.ofSeconds(3)).GET().build();
    try {
      var answer = client.send(request, HttpResponse.BodyHandlers.ofString());
      if (answer.statusCode() != 200) {
        throw new IOException("The key set answered " + answer.statusCode());
      }
      return answer.body();
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new InterruptedIOException("The download of a key set was interrupted");
    }
  }
}

package ec.edu.mentora.idn.infrastructure.keycloak;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** HTTP client for Keycloak with bounded waits and without following redirects. */
final class KeycloakRestClients {
  private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
  private static final Duration READ_TIMEOUT = Duration.ofSeconds(5);

  private KeycloakRestClients() {}

  static RestClient create(KeycloakSettings settings) {
    HttpClient http =
        HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(http);
    requests.setReadTimeout(READ_TIMEOUT);
    return RestClient.builder()
        .requestFactory(requests)
        .baseUrl(settings.baseUrl().toString())
        .build();
  }
}

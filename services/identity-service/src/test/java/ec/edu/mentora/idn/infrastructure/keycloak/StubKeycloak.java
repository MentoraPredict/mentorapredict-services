package ec.edu.mentora.idn.infrastructure.keycloak;

import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** A fake Keycloak on this machine with a fixed answer for the token and for the user. */
final class StubKeycloak implements AutoCloseable {
  static final String SECRET = "stub-secret";

  private final List<String> requests = new ArrayList<>();
  private Reply token = new Reply(200, "{\"access_token\":\"stub-token\"}");
  private Reply user = new Reply(404, "{}");
  private final LoopbackServer server = new LoopbackServer(this::handle);

  KeycloakConnections connections() {
    KeycloakSettings settings = settings();
    return institution ->
        new KeycloakConnections.Resolved(settings, new KeycloakPublicAddress(settings.baseUrl()));
  }

  KeycloakSettings settings() {
    return new KeycloakSettings(server.url(), "mentora", "identity-service", SECRET);
  }

  void answerToken(int status, String body) {
    token = new Reply(status, body);
  }

  void answerUser(int status, String body) {
    user = new Reply(status, body);
  }

  /** One line per request: method, path, authorization header and body. */
  List<String> requests() {
    return List.copyOf(requests);
  }

  private void handle(HttpExchange exchange) throws IOException {
    String path = exchange.getRequestURI().getPath();
    String authorization = exchange.getRequestHeaders().getFirst("Authorization");
    String sent = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    requests.add(exchange.getRequestMethod() + " " + path + " " + authorization + " " + sent);
    Reply reply = path.endsWith("/token") ? token : user;
    byte[] body = reply.body().getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().add("Content-Type", "application/json");
    if (reply.status() == 302) {
      exchange.getResponseHeaders().add("Location", "/elsewhere");
    }
    exchange.sendResponseHeaders(reply.status(), body.length);
    exchange.getResponseBody().write(body);
    exchange.close();
  }

  @Override
  public void close() {
    server.close();
  }

  private record Reply(int status, String body) {}
}

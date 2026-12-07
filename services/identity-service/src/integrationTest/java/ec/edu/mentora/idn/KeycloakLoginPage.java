package ec.edu.mentora.idn;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Test support: one browser on the login page of Keycloak, which keeps its cookies. */
final class KeycloakLoginPage {
  private static final Pattern ACTION = Pattern.compile("action=\"([^\"]+)\"");

  private final HttpClient browser =
      HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();

  // Copied by hand: Keycloak marks its cookies Secure and the test speaks HTTP.
  private final Map<String, String> cookies = new LinkedHashMap<>();

  /** Types the credentials and returns where Keycloak sends the browser. */
  URI signIn(String page, String username, String password) {
    HttpResponse<String> form = open(page);
    Matcher action = ACTION.matcher(form.body());
    if (!action.find()) {
      throw new IllegalStateException("No login form: " + form.statusCode());
    }
    HttpResponse<String> answer =
        send(
            HttpRequest.newBuilder(URI.create(action.group(1).replace("&amp;", "&")))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(
                    HttpRequest.BodyPublishers.ofString(
                        "username=" + encode(username) + "&password=" + encode(password))));
    return URI.create(
        answer
            .headers()
            .firstValue("location")
            .orElseThrow(() -> new IllegalStateException("Not signed in: " + answer.statusCode())));
  }

  /** Whether opening that page shows the form that asks for the password. */
  boolean asksForPassword(String page) {
    HttpResponse<String> answer = open(page);
    return answer.statusCode() == 200 && answer.body().contains("type=\"password\"");
  }

  private HttpResponse<String> open(String page) {
    return send(HttpRequest.newBuilder(URI.create(page)));
  }

  private HttpResponse<String> send(HttpRequest.Builder request) {
    if (!cookies.isEmpty()) {
      request.header(
          "Cookie",
          cookies.entrySet().stream()
              .map(cookie -> cookie.getKey() + "=" + cookie.getValue())
              .collect(Collectors.joining("; ")));
    }
    try {
      HttpResponse<String> response =
          browser.send(request.build(), HttpResponse.BodyHandlers.ofString());
      response.headers().allValues("set-cookie").forEach(this::keep);
      return response;
    } catch (IOException failure) {
      throw new IllegalStateException(failure);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(interrupted);
    }
  }

  private void keep(String header) {
    String pair = header.substring(0, header.indexOf(';'));
    int equals = pair.indexOf('=');
    cookies.put(pair.substring(0, equals), pair.substring(equals + 1));
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }
}

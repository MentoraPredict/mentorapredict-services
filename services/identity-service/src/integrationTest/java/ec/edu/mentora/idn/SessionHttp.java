package ec.edu.mentora.idn;

import com.jayway.jsonpath.JsonPath;
import ec.edu.mentora.idn.application.port.in.account.CreateLocalAccountResult;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Test support: the requests of an application against the routes of the sessions. */
// It translates the requests of a test into those of the web layer, with its own types.
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@TestComponent
class SessionHttp {
  static final String CHOSEN = "mi clave larga 2026";

  @Autowired private MockMvc mvc;
  @Autowired private LocalPeople people;

  /** Gives somebody a local account and signs them in on their phone with a chosen password. */
  Signed newSignedIn() {
    UUID method = people.localMethod(true);
    CreateLocalAccountResult.Issued account = people.newAccount();
    MockHttpServletResponse response =
        signIn(
            method, credentials(account.username(), account.temporaryPassword(), "MOBILE", CHOSEN));
    return new Signed(method, account, response);
  }

  static Map<String, String> credentials(
      String username, String password, String client, @Nullable String chosen) {
    Map<String, String> body = new LinkedHashMap<>();
    body.put("username", username);
    body.put("password", password);
    body.put("client", client);
    if (chosen != null) {
      body.put("newPassword", chosen);
    }
    return body;
  }

  MockHttpServletResponse signIn(UUID method, Map<String, String> credentials) {
    Map<String, String> body = new LinkedHashMap<>(credentials);
    body.put("methodId", method.toString());
    return send(post("/v1/sessions", body));
  }

  MockHttpServletResponse renew(String refreshToken) {
    return send(post("/v1/sessions/renewal", Map.of("refreshToken", refreshToken)));
  }

  /** A request of the browser, which keeps the token in the cookie. */
  MockHttpServletResponse withCookie(String route, Cookie cookie, boolean csrfHeader) {
    MockHttpServletRequestBuilder request = MockMvcRequestBuilders.post(route).cookie(cookie);
    return send(csrfHeader ? request.header("X-Mentora-CSRF", "1") : request);
  }

  MockHttpServletResponse changePassword(String accessToken, String current, String chosen) {
    var request =
        post("/v1/password-changes", Map.of("currentPassword", current, "newPassword", chosen));
    return send(
        accessToken.isEmpty() ? request : request.header("Authorization", "Bearer " + accessToken));
  }

  MockHttpServletResponse send(MockHttpServletRequestBuilder request) {
    try {
      return mvc.perform(request).andReturn().getResponse();
    } catch (Exception failure) {
      throw new IllegalStateException(failure);
    }
  }

  static MockHttpServletRequestBuilder post(String route, Map<String, String> body) {
    String json =
        body.entrySet().stream()
            .map(field -> "\"" + field.getKey() + "\":\"" + field.getValue() + "\"")
            .collect(Collectors.joining(",", "{", "}"));
    return MockMvcRequestBuilders.post(route).contentType(MediaType.APPLICATION_JSON).content(json);
  }

  static String field(MockHttpServletResponse response, String name) {
    return JsonPath.read(text(response), "$." + name);
  }

  static String text(MockHttpServletResponse response) {
    return new String(response.getContentAsByteArray(), StandardCharsets.UTF_8);
  }

  static String claims(String accessToken) {
    return new String(
        Base64.getUrlDecoder().decode(accessToken.split("\\.", -1)[1]), StandardCharsets.UTF_8);
  }

  /** The method, the account and the answer that opened its session. */
  record Signed(
      UUID method, CreateLocalAccountResult.Issued account, MockHttpServletResponse response) {
    String accessToken() {
      return field(response, "accessToken");
    }

    String refreshToken() {
      return field(response, "refreshToken");
    }
  }
}

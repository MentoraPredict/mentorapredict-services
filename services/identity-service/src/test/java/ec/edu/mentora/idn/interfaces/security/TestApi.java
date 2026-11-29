package ec.edu.mentora.idn.interfaces.security;

import java.util.Map;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Test support: sends requests through the filters of the application. */
@TestComponent
class TestApi {
  private final MockMvc mvc;

  TestApi(MockMvc mvc) {
    this.mvc = mvc;
  }

  /** Calls a route with a bearer token; an empty token sends no credentials. */
  Reply call(String method, String path, String token) {
    return call(method, path, token, Map.of());
  }

  Reply call(String method, String path, String token, Map<String, String> headers) {
    var request = MockMvcRequestBuilders.request(HttpMethod.valueOf(method), path);
    headers.forEach(request::header);
    if (!token.isEmpty()) {
      request.header("Authorization", "Bearer " + token);
    }
    try {
      var response = mvc.perform(request).andReturn().getResponse();
      return new Reply(response.getStatus(), response.getContentAsString());
    } catch (Exception failure) {
      throw new IllegalStateException(failure);
    }
  }

  record Reply(int status, String body) {}
}

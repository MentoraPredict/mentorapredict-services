package ec.edu.mentora.idn.interfaces.security;

import java.util.Map;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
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
    return call(MockMvcRequestBuilders.request(HttpMethod.valueOf(method), path), token, headers);
  }

  Reply post(String path, String token, Map<String, String> headers, String body) {
    return call(
        MockMvcRequestBuilders.post(path).contentType("application/json").content(body),
        token,
        headers);
  }

  Reply put(String path, String token, Map<String, String> headers, String body) {
    return call(
        MockMvcRequestBuilders.put(path).contentType("application/json").content(body),
        token,
        headers);
  }

  private Reply call(
      MockHttpServletRequestBuilder request, String token, Map<String, String> headers) {
    headers.forEach(request::header);
    if (!token.isEmpty()) {
      request.header("Authorization", "Bearer " + token);
    }
    try {
      var response = mvc.perform(request).andReturn().getResponse();
      String challenge = response.getHeader("WWW-Authenticate");
      return new Reply(
          response.getStatus(), response.getContentAsString(), challenge == null ? "" : challenge);
    } catch (Exception failure) {
      throw new IllegalStateException(failure);
    }
  }

  /** The status, the body and the authentication challenge, empty when there is none. */
  record Reply(int status, String body, String challenge) {}
}

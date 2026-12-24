package ec.edu.mentora.platform.authorization;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Calls every route a service maps, so a test notices a route that is added without protection. The
 * routes come from the application itself, not from a list kept by hand.
 */
public final class EveryRoute {
  /** A route that reached its controller, which failed because the test gives it nothing. */
  public static final int REACHED_THE_CONTROLLER = 0;

  private static final Pattern VARIABLE = Pattern.compile("\\{[^/]+}");

  private EveryRoute() {}

  /** The status answered to each route, written as {@code GET /v1/things/{id}}, with this token. */
  public static Map<String, Integer> answers(
      MockMvc mvc, RequestMappingHandlerMapping mappings, String token) {
    Map<String, Integer> answers = new TreeMap<>();
    for (RequestMappingInfo mapping : mappings.getHandlerMethods().keySet()) {
      for (String path : mapping.getPatternValues()) {
        for (var method : mapping.getMethodsCondition().getMethods()) {
          answers.put(method.name() + " " + path, answer(mvc, method.asHttpMethod(), path, token));
        }
      }
    }
    return answers;
  }

  private static int answer(MockMvc mvc, HttpMethod method, String path, String token) {
    String called = VARIABLE.matcher(path).replaceAll("1");
    try {
      return mvc.perform(
              request(method, called).secure(true).header("Authorization", "Bearer " + token))
          .andReturn()
          .getResponse()
          .getStatus();
    } catch (Exception failedInside) {
      return REACHED_THE_CONTROLLER;
    }
  }
}

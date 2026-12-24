package ec.edu.mentora.platform.authorization;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

/** The answers to a refused token, with the body that the API has always used for them. */
final class Refusals {
  private Refusals() {}

  static void write(HttpServletResponse response, TokenRefusal refusal) throws IOException {
    int status = refusal.status();
    response.setStatus(status);
    String message = "Service unavailable";
    if (status == HttpServletResponse.SC_UNAUTHORIZED) {
      response.setHeader("WWW-Authenticate", "Bearer error=\"invalid_token\"");
      message = "Unauthorized";
    } else if (status == HttpServletResponse.SC_FORBIDDEN) {
      message = "Forbidden";
    }
    response.setContentType("application/json");
    response.getWriter().write("{\"message\":\"" + message + "\"}");
  }
}

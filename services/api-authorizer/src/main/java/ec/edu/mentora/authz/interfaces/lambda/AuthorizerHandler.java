package ec.edu.mentora.authz.interfaces.lambda;

import ec.edu.mentora.authz.application.port.in.AuthorizeRequestUseCase;
import java.util.Map;
import java.util.ServiceLoader;

/**
 * The handler of the Lambda TOKEN authorizer: {@code
 * ec.edu.mentora.authz.interfaces.lambda.AuthorizerHandler::handle}.
 */
public final class AuthorizerHandler {
  private final AuthorizeRequestUseCase authorizer;

  public AuthorizerHandler() {
    this(packaged());
  }

  AuthorizerHandler(AuthorizeRequestUseCase authorizer) {
    this.authorizer = authorizer;
  }

  public Map<String, Object> handle(Map<String, Object> event) {
    if (!(event.get("methodArn") instanceof String method)) {
      throw GatewayAnswer.unavailable();
    }
    var header = event.get("authorizationToken") instanceof String text ? text : null;
    return GatewayAnswer.to(authorizer.authorize(header), method);
  }

  private static AuthorizeRequestUseCase packaged() {
    return ServiceLoader.load(
            AuthorizeRequestUseCase.class, AuthorizerHandler.class.getClassLoader())
        .findFirst()
        .orElseThrow(() -> new IllegalStateException("No authorizer is packaged"));
  }
}

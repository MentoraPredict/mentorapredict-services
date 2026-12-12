package ec.edu.mentora.authz.application.port.in;

import ec.edu.mentora.authz.domain.decision.Decision;
import org.jspecify.annotations.Nullable;

/** Decides whether a request reaches a service. */
public interface AuthorizeRequestUseCase {

  Decision authorize(@Nullable String authorizationHeader);
}

package ec.edu.mentora.classroom.infrastructure.security;

import ec.edu.mentora.classroom.application.port.out.BearerTokenProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/** Reads the raw bearer token that the resource server already validated. */
@Component
class JwtBearerTokenProvider implements BearerTokenProvider {

  @Override
  public String actual() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)
        || !authentication.isAuthenticated()) {
      throw new AccessDeniedException("A valid bearer token is required");
    }
    return jwtAuthentication.getToken().getTokenValue();
  }
}

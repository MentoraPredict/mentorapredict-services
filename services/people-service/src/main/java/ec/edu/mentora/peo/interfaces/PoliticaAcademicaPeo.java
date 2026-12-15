package ec.edu.mentora.peo.interfaces;

import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/** Defaults to denial; the unapproved policy is restricted to synthetic local use. */
@Component("politicaAcademicaPeo")
public class PoliticaAcademicaPeo {
  private static final Set<String> ALLOWED =
      Set.of("listarPeriodosAcademicos", "obtenerPeriodoAcademico", "consultarEstructuraAcademica");
  private final Environment environment;
  private final boolean enabled;
  private final String tenant;
  private final String subject;

  public PoliticaAcademicaPeo(
      Environment environment,
      @Value("${peo.academia.local-policy.enabled:false}") boolean enabled,
      @Value("${peo.academia.local-policy.tenant:}") String tenant,
      @Value("${peo.academia.local-policy.subject:}") String subject) {
    this.environment = environment;
    this.enabled = enabled;
    this.tenant = tenant;
    this.subject = subject;
  }

  public boolean permite(Authentication authentication, String metodo) {
    if (!enabled
        || !environment.matchesProfiles("local-synthetic & !prod & !qa")
        || !ALLOWED.contains(metodo)
        || !(authentication instanceof JwtAuthenticationToken jwt)
        || !authentication.isAuthenticated()) {
      return false;
    }
    try {
      UUID esperado = UUID.fromString(tenant);
      UUID sujeto = UUID.fromString(subject);
      return esperado.equals(TenantContext.require())
          && esperado.toString().equals(jwt.getToken().getClaimAsString("tid"))
          && sujeto.toString().equals(jwt.getToken().getSubject())
          && authentication.getAuthorities().stream()
              .anyMatch(authority -> "ROLE_ADM".equals(authority.getAuthority()));
    } catch (IllegalArgumentException | IllegalStateException error) {
      return false;
    }
  }
}

package ec.edu.mentora.peo.interfaces;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class PoliticaAcademicaPeoTest {
  @AfterEach
  void clear() {
    TenantContext.clear();
  }

  @Test
  void soloPermiteLecturaEnPerfilLocalConSujetoYTenantFijados() {
    UUID tenant = UUID.randomUUID();
    UUID subject = UUID.randomUUID();
    var environment = new MockEnvironment();
    environment.setActiveProfiles("local-synthetic");
    var policy = new PoliticaAcademicaPeo(environment, true, tenant.toString(), subject.toString());
    var jwt =
        Jwt.withTokenValue("synthetic")
            .header("alg", "none")
            .subject(subject.toString())
            .claim("tid", tenant.toString())
            .build();
    var authentication =
        new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_ADM")));
    TenantContext.set(tenant);
    assertThat(policy.permite(authentication, "listarPeriodosAcademicos")).isTrue();
    assertThat(policy.permite(authentication, "crearPeriodoAcademico")).isFalse();
    var otroSujeto =
        Jwt.withTokenValue("synthetic")
            .header("alg", "none")
            .subject(UUID.randomUUID().toString())
            .claim("tid", tenant.toString())
            .build();
    var noAutorizado =
        new JwtAuthenticationToken(otroSujeto, List.of(new SimpleGrantedAuthority("ROLE_ADM")));
    assertThat(policy.permite(noAutorizado, "listarPeriodosAcademicos")).isFalse();
    TenantContext.set(UUID.randomUUID());
    assertThat(policy.permite(authentication, "listarPeriodosAcademicos")).isFalse();
    environment.setActiveProfiles("local-synthetic", "prod");
    TenantContext.set(tenant);
    assertThat(policy.permite(authentication, "listarPeriodosAcademicos")).isFalse();
  }
}

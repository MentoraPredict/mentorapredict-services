package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.peo.interfaces.TenantContextFilter;
import ec.edu.mentora.platform.tenant.TenantContext;
import jakarta.servlet.ServletException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class TenantContextFilterTest {
  private final TenantContextFilter filter = new TenantContextFilter();

  @AfterEach
  void clearContext() {
    TenantContext.clear();
    SecurityContextHolder.clearContext();
  }

  @Test
  void authenticatedTenantIsScopedToEachRequest() throws Exception {
    UUID tenantA = UUID.fromString("018f0000-0000-7000-8000-000000000001");
    UUID tenantB = UUID.fromString("018f0000-0000-7000-8000-000000000002");
    authenticate(tenantA.toString());
    filter.doFilter(
        new MockHttpServletRequest(),
        new MockHttpServletResponse(),
        (request, response) -> assertThat(TenantContext.require()).isEqualTo(tenantA));
    assertThat(TenantContext.current()).isEmpty();
    authenticate(tenantB.toString());
    filter.doFilter(
        new MockHttpServletRequest(),
        new MockHttpServletResponse(),
        (request, response) -> assertThat(TenantContext.require()).isEqualTo(tenantB));
    assertThat(TenantContext.current()).isEmpty();
  }

  @Test
  void exceptionStillClearsTenant() {
    authenticate("018f0000-0000-7000-8000-000000000001");
    assertThatThrownBy(
            () ->
                filter.doFilter(
                    new MockHttpServletRequest(),
                    new MockHttpServletResponse(),
                    (request, response) -> {
                      throw new ServletException("synthetic failure");
                    }))
        .isInstanceOf(ServletException.class);
    assertThat(TenantContext.current()).isEmpty();
  }

  @Test
  void invalidTenantIsRejectedWithoutCallingTheChain() throws Exception {
    authenticate("not-a-uuid");
    MockHttpServletResponse response = new MockHttpServletResponse();
    filter.doFilter(
        new MockHttpServletRequest(),
        response,
        (request, ignored) -> {
          throw new AssertionError("chain must not run");
        });
    assertThat(response.getStatus()).isEqualTo(403);
    assertThat(TenantContext.current()).isEmpty();
  }

  @Test
  void unauthenticatedJwtDoesNotEstablishTenant() throws Exception {
    Jwt jwt =
        Jwt.withTokenValue("synthetic")
            .header("alg", "none")
            .claim("tid", "018f0000-0000-7000-8000-000000000001")
            .build();
    SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    filter.doFilter(
        new MockHttpServletRequest(),
        new MockHttpServletResponse(),
        (request, response) -> assertThat(TenantContext.current()).isEmpty());
  }

  private static void authenticate(String tenant) {
    Jwt jwt = Jwt.withTokenValue("synthetic").header("alg", "none").claim("tid", tenant).build();
    SecurityContextHolder.getContext()
        .setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
  }
}

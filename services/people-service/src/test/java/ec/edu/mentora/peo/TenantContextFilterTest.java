package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.peo.interfaces.TenantContextFilter;
import ec.edu.mentora.platform.tenant.TenantContext;
import jakarta.servlet.ServletException;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class TenantContextFilterTest {
  private final TenantContextFilter filter = new TenantContextFilter();

  @AfterEach
  void clearContext() {
    TenantContext.clear();
    TenantFilterJwt.clear();
  }

  @Test
  void authenticatedTenantIsScopedToEachRequest() throws Exception {
    String tenantA = "018f0000-0000-7000-8000-000000000001";
    String tenantB = "018f0000-0000-7000-8000-000000000002";
    TenantFilterJwt.authenticated(tenantA);
    filter.doFilter(
        new MockHttpServletRequest(),
        new MockHttpServletResponse(),
        (request, response) -> assertThat(TenantContext.require().toString()).isEqualTo(tenantA));
    assertThat(TenantContext.current()).isEmpty();
    TenantFilterJwt.authenticated(tenantB);
    filter.doFilter(
        new MockHttpServletRequest(),
        new MockHttpServletResponse(),
        (request, response) -> assertThat(TenantContext.require().toString()).isEqualTo(tenantB));
    assertThat(TenantContext.current()).isEmpty();
  }

  @Test
  void exceptionStillClearsTenant() {
    TenantFilterJwt.authenticated("018f0000-0000-7000-8000-000000000001");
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
    TenantContext.set(UUID.randomUUID());
    TenantFilterJwt.authenticated("not-a-uuid");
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
    TenantContext.set(UUID.randomUUID());
    TenantFilterJwt.unauthenticated("018f0000-0000-7000-8000-000000000001");
    filter.doFilter(
        new MockHttpServletRequest(),
        new MockHttpServletResponse(),
        (request, response) -> assertThat(TenantContext.current()).isEmpty());
    assertThat(TenantContext.current()).isEmpty();
  }

  @Test
  void unauthenticatedChainCannotLeaveTenantBehind() throws Exception {
    TenantFilterJwt.clear();
    filter.doFilter(
        new MockHttpServletRequest(),
        new MockHttpServletResponse(),
        (request, response) -> TenantContext.set(UUID.randomUUID()));
    assertThat(TenantContext.current()).isEmpty();
  }

  @Test
  void clientSuppliedTenantCannotReplaceAuthenticatedClaim() throws Exception {
    String tenant = "018f0000-0000-7000-8000-000000000001";
    String other = "018f0000-0000-7000-8000-000000000002";
    TenantFilterJwt.authenticated(tenant);
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader("X-Tenant-Id", other);
    request.addParameter("tenantId", other);
    filter.doFilter(
        request,
        new MockHttpServletResponse(),
        (ignored, response) -> assertThat(TenantContext.require().toString()).isEqualTo(tenant));
    assertThat(TenantContext.current()).isEmpty();
  }
}

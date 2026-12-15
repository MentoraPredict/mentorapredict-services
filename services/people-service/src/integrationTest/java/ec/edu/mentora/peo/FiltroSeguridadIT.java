package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.peo.interfaces.TenantContextFilter;
import jakarta.servlet.Filter;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.ApplicationContext;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.FilterChainProxy;

@PruebaDeIntegracion
class FiltroSeguridadIT {
  @Autowired private ApplicationContext context;
  @Autowired private FilterChainProxy securityFilters;

  @Test
  void tenantFilterIsRegisteredOnceOnlyInSecurityChainAfterBearer() {
    assertThat(context.getBeansOfType(TenantContextFilter.class)).hasSize(1);
    FilterRegistrationBean<?> registration =
        (FilterRegistrationBean<?>) context.getBean("tenantContextFilterRegistration");
    assertThat(registration.isEnabled()).isFalse();
    List<Filter> filters = Objects.requireNonNull(securityFilters.getFilters("/v1/personas"));
    assertThat(filters.stream().filter(TenantContextFilter.class::isInstance)).hasSize(1);
    int bearer = -1;
    int tenant = -1;
    for (int index = 0; index < filters.size(); index++) {
      if (filters.get(index) instanceof BearerTokenAuthenticationFilter) {
        bearer = index;
      }
      if (filters.get(index) instanceof TenantContextFilter) {
        tenant = index;
      }
    }
    assertThat(bearer).isGreaterThanOrEqualTo(0);
    assertThat(tenant).isGreaterThan(bearer);
  }
}

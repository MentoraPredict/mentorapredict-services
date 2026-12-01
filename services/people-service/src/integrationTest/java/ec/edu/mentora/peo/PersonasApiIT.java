package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ec.edu.mentora.peo.interfaces.TenantContextFilter;
import jakarta.servlet.Filter;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@PruebaDeIntegracion
class PersonasApiIT {
  @Autowired private MockMvc mvc;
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

  @Test
  void creaPersonaYElRlsLaOcultaALaInstitucionAjena() throws Exception {
    UUID tenantA = UUID.randomUUID();
    MvcResult creado =
        mvc.perform(
                post("/v1/personas")
                    .with(usuario(tenantA))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"datosCifrados\":\"AQIDBA==\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.datosCifrados").doesNotExist())
            .andReturn();
    String id = JsonPath.read(creado.getResponse().getContentAsString(), "$.id");

    mvc.perform(get("/v1/personas/{id}", id).with(usuario(tenantA)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(id));
    mvc.perform(get("/v1/personas/{id}", id).with(usuario(UUID.randomUUID())))
        .andExpect(status().isNotFound());
  }

  private RequestPostProcessor usuario(UUID tenantId) {
    return jwt()
        .jwt(token -> token.claim("tid", tenantId.toString()))
        .authorities(new SimpleGrantedAuthority("ROLE_ADM"));
  }
}

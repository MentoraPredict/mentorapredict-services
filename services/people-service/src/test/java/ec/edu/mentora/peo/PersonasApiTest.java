package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

class PersonasApiTest extends ContextoPersonasApi {

  @Test
  void contextoMockeaPersistenciaParaProbarLaApiSinBaseDeDatos() {
    assertThat(jdbc()).isNotNull();
  }

  @Test
  void exigeToken() throws Exception {
    mvc().perform(get("/v1/personas")).andExpect(status().isUnauthorized());
  }

  @Test
  void rechazaTokenMalformado() throws Exception {
    mvc()
        .perform(get("/v1/personas").header("Authorization", "Bearer invalid"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void rechazaTokenSinInstitucion() throws Exception {
    mvc()
        .perform(
            get("/v1/personas").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADM"))))
        .andExpect(status().isForbidden());
  }

  @Test
  void exigeUnTenantDelToken() throws Exception {
    mvc()
        .perform(
            get("/v1/personas")
                .with(
                    jwt()
                        .authorities(new SimpleGrantedAuthority("ROLE_ADM"))
                        .jwt(token -> token.claim("tid", "not-a-uuid"))))
        .andExpect(status().isForbidden());
  }

  @Test
  void limitaElAccesoArolesAdministrativosInstitucionales() throws Exception {
    mvc()
        .perform(
            get("/v1/personas")
                .with(
                    jwt()
                        .authorities(new SimpleGrantedAuthority("ROLE_EST"))
                        .jwt(token -> token.claim("tid", UUID.randomUUID().toString()))))
        .andExpect(status().isForbidden());
  }
}

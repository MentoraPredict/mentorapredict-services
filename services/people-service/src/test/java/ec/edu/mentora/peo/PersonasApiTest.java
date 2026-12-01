package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.mentora.peo.application.PersonaResumen;
import ec.edu.mentora.peo.application.port.in.PersonasUseCase;
import ec.edu.mentora.peo.domain.EstadoPersona;
import ec.edu.mentora.peo.interfaces.ManejadorErroresPeo;
import ec.edu.mentora.peo.interfaces.SeguridadPeoConfig;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
    properties = {
      "DB_URL=jdbc:postgresql://localhost:5434/people",
      "DB_USER=peo_app",
      "DB_PASSWORD=peo_app",
      "DB_MIGRATION_USER=peo_migrator",
      "DB_MIGRATION_PASSWORD=peo_migrator",
      "spring.flyway.enabled=false",
      "peo.events.relay-enabled=false"
    })
@AutoConfigureMockMvc
@Import({SeguridadPeoConfig.class, ManejadorErroresPeo.class})
class PersonasApiTest {
  @Autowired private MockMvc mvc;
  @MockitoBean private PersonasUseCase gestion;
  @MockitoBean private JdbcTemplate jdbc;

  @Test
  void contextoMockeaPersistenciaParaProbarLaApiSinBaseDeDatos() {
    assertThat(jdbc).isNotNull();
  }

  @Test
  void exigeToken() throws Exception {
    mvc.perform(get("/v1/personas")).andExpect(status().isUnauthorized());
  }

  @Test
  void rechazaTokenMalformado() throws Exception {
    mvc.perform(get("/v1/personas").header("Authorization", "Bearer invalid"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void rechazaTokenSinInstitucion() throws Exception {
    mvc.perform(get("/v1/personas").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADM"))))
        .andExpect(status().isForbidden());
  }

  @Test
  void exigeUnTenantDelToken() throws Exception {
    mvc.perform(
            get("/v1/personas")
                .with(
                    jwt()
                        .authorities(new SimpleGrantedAuthority("ROLE_ADM"))
                        .jwt(token -> token.claim("tid", "not-a-uuid"))))
        .andExpect(status().isForbidden());
  }

  @Test
  void limitaElAccesoArolesAdministrativosInstitucionales() throws Exception {
    mvc.perform(
            get("/v1/personas")
                .with(
                    jwt()
                        .authorities(new SimpleGrantedAuthority("ROLE_EST"))
                        .jwt(token -> token.claim("tid", UUID.randomUUID().toString()))))
        .andExpect(status().isForbidden());
  }

  @Test
  void respuestaNoIncluyeAtributosPersonalesCifrados() throws Exception {
    UUID personaId = UUID.randomUUID();
    when(gestion.consultar(personaId))
        .thenReturn(new PersonaResumen(personaId, EstadoPersona.ACTIVA, Set.of("ESTUDIANTE")));

    mvc.perform(
            get("/v1/personas/{id}", personaId)
                .with(
                    jwt()
                        .authorities(new SimpleGrantedAuthority("ROLE_SEC"))
                        .jwt(token -> token.claim("tid", UUID.randomUUID().toString()))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(personaId.toString()))
        .andExpect(jsonPath("$.datosCifrados").doesNotExist());
  }
}

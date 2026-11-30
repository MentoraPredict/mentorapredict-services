package ec.edu.mentora.peo;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.mentora.peo.application.PersonaResumen;
import ec.edu.mentora.peo.application.port.in.PersonasUseCase;
import ec.edu.mentora.peo.domain.EstadoPersona;
import ec.edu.mentora.peo.interfaces.ManejadorErroresPeo;
import ec.edu.mentora.peo.interfaces.PersonasController;
import ec.edu.mentora.peo.interfaces.SeguridadPeoConfig;
import ec.edu.mentora.peo.interfaces.TenantContextFilter;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(PersonasController.class)
@Import({SeguridadPeoConfig.class, TenantContextFilter.class, ManejadorErroresPeo.class})
class PersonasApiTest {
  @Autowired private MockMvc mvc;
  @MockitoBean private PersonasUseCase gestion;

  @Test
  void exigeToken() throws Exception {
    mvc.perform(get("/v1/personas")).andExpect(status().isUnauthorized());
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
        .thenReturn(
            new PersonaResumen(
                personaId, EstadoPersona.ACTIVA, Set.of("ESTUDIANTE")));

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

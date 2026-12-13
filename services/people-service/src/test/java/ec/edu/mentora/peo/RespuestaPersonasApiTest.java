package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.mentora.peo.application.PersonaResumen;
import ec.edu.mentora.peo.domain.EstadoPersona;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

class RespuestaPersonasApiTest extends ContextoPersonasApi {

  @Test
  void respuestaNoIncluyeAtributosPersonalesCifrados() throws Exception {
    UUID personaId = UUID.randomUUID();
    when(gestion().consultar(personaId))
        .thenReturn(new PersonaResumen(personaId, EstadoPersona.ACTIVA, Set.of("ESTUDIANTE")));

    mvc()
        .perform(
            get("/v1/personas/{id}", personaId)
                .with(
                    jwt()
                        .authorities(new SimpleGrantedAuthority("ROLE_SEC"))
                        .jwt(token -> token.claim("tid", UUID.randomUUID().toString()))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(personaId.toString()))
        .andExpect(jsonPath("$.datosCifrados").doesNotExist());
  }

  @Test
  void errorDePersistenciaNoExponeDetalleNiTraza() throws Exception {
    UUID personaId = UUID.randomUUID();
    when(gestion().consultar(personaId))
        .thenThrow(
            new DataIntegrityViolationException(
                "datos-sensibles SELECT clave FROM tabla_interna credencial-sintetica"));
    var respuesta =
        mvc()
            .perform(
                get("/v1/personas/{id}", personaId)
                    .with(
                        jwt()
                            .authorities(new SimpleGrantedAuthority("ROLE_SEC"))
                            .jwt(token -> token.claim("tid", UUID.randomUUID().toString()))))
            .andExpect(status().isConflict())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(respuesta)
        .doesNotContain(
            "datos-sensibles",
            "SELECT",
            "tabla_interna",
            "credencial-sintetica",
            "DataIntegrityViolationException",
            "stackTrace",
            "at ec.edu.");
  }
}

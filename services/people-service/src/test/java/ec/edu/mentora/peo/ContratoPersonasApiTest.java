package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.assertArg;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.mentora.peo.application.PaginaPersonas;
import ec.edu.mentora.peo.domain.EstadoPersona;
import ec.edu.mentora.peo.domain.RolInstitucional;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class ContratoPersonasApiTest extends ContextoPersonasApi {
  private static final UUID ID = UUID.fromString("018f0000-0000-7000-8000-000000000001");

  @Test
  void interpretaFiltroDeepObjectYDevuelvePaginacion() throws Exception {
    when(gestion().listar(any())).thenReturn(new PaginaPersonas(List.of(), 2, 10, 0, 0));
    mvc()
        .perform(
            get("/v1/personas")
                .with(usuario())
                .param("filtro[id]", ID.toString())
                .param("filtro[rol]", "ESTUDIANTE")
                .param("filtro[estado]", "ACTIVA")
                .param("filtro[pagina]", "2")
                .param("filtro[tamano]", "10"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.pagina").value(2))
        .andExpect(jsonPath("$.tamano").value(10));
    verify(gestion())
        .listar(
            assertArg(
                filtro -> {
                  assertThat(filtro.id()).isEqualTo(ID);
                  assertThat(filtro.rol()).isEqualTo(RolInstitucional.ESTUDIANTE);
                  assertThat(filtro.estado()).isEqualTo(EstadoPersona.ACTIVA);
                  assertThat(filtro.pagina()).isEqualTo(2);
                  assertThat(filtro.tamano()).isEqualTo(10);
                }));
  }

  @Test
  void rechazaFiltroFueraDeRango() throws Exception {
    mvc()
        .perform(get("/v1/personas").with(usuario()).param("filtro[tamano]", "101"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void rechazaPropiedadesAjenasAlContrato() throws Exception {
    mvc()
        .perform(
            post("/v1/personas")
                .with(usuario())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"datosCifrados\":\"YQ==\",\"extra\":true}"))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
  }

  @Test
  void rechazaCamposRequeridosAusentes() throws Exception {
    mvc()
        .perform(
            post("/v1/personas")
                .with(usuario())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    mvc()
        .perform(
            put("/v1/personas/{id}/perfiles/estudiante", ID)
                .with(usuario())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"codigoInstitucional\":\"   \"}"))
        .andExpect(status().isBadRequest());
  }

  private RequestPostProcessor usuario() {
    return jwt()
        .authorities(new SimpleGrantedAuthority("ROLE_ADM"))
        .jwt(token -> token.claim("tid", ID.toString()));
  }
}

package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@PruebaDeIntegracion
class PersonasApiIT {
  @Autowired private MockMvc mvc;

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
    mvc.perform(
            get("/v1/personas/{id}", id)
                .with(usuario(UUID.randomUUID()))
                .header("X-Tenant-Id", tenantA.toString())
                .param("tenantId", tenantA.toString()))
        .andExpect(status().isNotFound());
  }

  @Test
  void noPermiteActualizarPersonaAjenaNiSeleccionarTenantEnElCuerpo() throws Exception {
    UUID tenantA = UUID.randomUUID();
    UUID tenantB = UUID.randomUUID();
    MvcResult creado =
        mvc.perform(
                post("/v1/personas")
                    .with(usuario(tenantA))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"datosCifrados\":\"AQIDBA==\"}"))
            .andExpect(status().isCreated())
            .andReturn();
    String id = JsonPath.read(creado.getResponse().getContentAsString(), "$.id");

    mvc.perform(
            put("/v1/personas/{id}", id)
                .with(usuario(tenantB))
                .header("X-Tenant-Id", tenantA.toString())
                .param("tenantId", tenantA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"datosCifrados\":\"BQY=\"}"))
        .andExpect(status().isNotFound());

    MvcResult intento =
        mvc.perform(
                post("/v1/personas")
                    .with(usuario(tenantB))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"datosCifrados\":\"AQIDBA==\",\"tenantId\":\"" + tenantA + "\"}"))
            .andReturn();
    int estado = intento.getResponse().getStatus();
    assertThat(estado).isIn(201, 400);
    if (estado == 201) {
      String idCreado = JsonPath.read(intento.getResponse().getContentAsString(), "$.id");
      mvc.perform(get("/v1/personas/{id}", idCreado).with(usuario(tenantB)))
          .andExpect(status().isOk());
      mvc.perform(get("/v1/personas/{id}", idCreado).with(usuario(tenantA)))
          .andExpect(status().isNotFound());
    }
  }

  private RequestPostProcessor usuario(UUID tenantId) {
    return jwt()
        .jwt(token -> token.claim("tid", tenantId.toString()))
        .authorities(new SimpleGrantedAuthority("ROLE_ADM"));
  }
}

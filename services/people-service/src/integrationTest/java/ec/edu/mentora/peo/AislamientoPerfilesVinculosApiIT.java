package ec.edu.mentora.peo;

import static ec.edu.mentora.peo.PersonasApiIT.usuario;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.mentora.peo.domain.PerfilEstudiante;
import ec.edu.mentora.peo.domain.PerfilRepresentante;
import ec.edu.mentora.peo.domain.Persona;
import ec.edu.mentora.peo.infrastructure.PerfilesJdbcAdapter;
import ec.edu.mentora.peo.infrastructure.PersonaCommandsJdbcAdapter;
import ec.edu.mentora.peo.infrastructure.VinculosJdbcAdapter;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

@PruebaDeIntegracion
class AislamientoPerfilesVinculosApiIT {
  @Autowired private MockMvc mvc;
  @Autowired private PersonaCommandsJdbcAdapter personas;
  @Autowired private PerfilesJdbcAdapter perfiles;
  @Autowired private VinculosJdbcAdapter vinculos;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private Flyway flyway;
  @Autowired private TransactionTemplate transaccion;
  private final UUID tenantA = UUID.randomUUID();
  private final UUID tenantB = UUID.randomUUID();
  private AislamientoHttpConsultas consultas;

  @BeforeEach
  void preparar() {
    consultas = new AislamientoHttpConsultas(jdbc, flyway, transaccion);
  }

  @AfterEach
  void limpiar() {
    TenantContext.clear();
  }

  @Test
  void noRegistraNiModificaPerfilesAjenosYPermiteLosPropios() throws Exception {
    UUID persona = persona(tenantA);
    for (TipoPerfil tipo : TipoPerfil.values()) {
      int antesA = consultas.eventos(tenantA);
      int antesB = consultas.eventos(tenantB);
      putPerfil(tipo, persona, tenantB, "AJENO").andExpect(status().isNotFound());
      assertThat(consultas.perfil(tenantA, persona, tipo.sql)).isEmpty();
      assertThat(consultas.perfil(tenantB, persona, tipo.sql)).isEmpty();
      assertSinEventos(antesA, antesB);
      putPerfil(tipo, persona, tenantA, "LOCAL").andExpect(status().isOk());
      assertThat(consultas.perfil(tenantA, persona, tipo.sql)).containsExactly(tipo.valorLocal);
      assertThat(consultas.eventos(tenantA)).isEqualTo(antesA + 1);
      putPerfil(tipo, persona, tenantB, "AJENO").andExpect(status().isNotFound());
      assertThat(consultas.perfil(tenantA, persona, tipo.sql)).containsExactly(tipo.valorLocal);
      assertSinEventos(antesA + 1, antesB);
      consultarPerfil(tipo, persona);
      assertSinEventos(antesA + 1, antesB);
    }
  }

  @Test
  void rechazaVinculosCruzadosYPermiteAsociarYConsultarLosPropios() throws Exception {
    Par par = prepararVinculos();
    int antesA = consultas.eventos(tenantA);
    int antesB = consultas.eventos(tenantB);
    asociar(tenantA, par.estudianteA(), par.representanteB()).andExpect(status().isNotFound());
    asociar(tenantB, par.estudianteB(), par.representanteA()).andExpect(status().isNotFound());
    asociar(tenantB, par.estudianteA(), par.representanteB()).andExpect(status().isNotFound());
    consultarVinculos(tenantB, par.estudianteA()).andExpect(status().isNotFound());
    assertSinEventos(antesA, antesB);
    assertVinculosVacios(par);
    asociar(tenantA, par.estudianteA(), par.representanteA()).andExpect(status().isCreated());
    asociar(tenantB, par.estudianteB(), par.representanteB()).andExpect(status().isCreated());
    assertThat(consultas.eventos(tenantA)).isEqualTo(antesA + 1);
    assertThat(consultas.eventos(tenantB)).isEqualTo(antesB + 1);
    consultarVinculos(tenantA, par.estudianteA())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].representanteId").value(par.representanteA().toString()));
    consultarVinculos(tenantB, par.estudianteB())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].representanteId").value(par.representanteB().toString()));
    consultarVinculos(tenantB, par.estudianteA()).andExpect(status().isNotFound());
    assertSinEventos(antesA + 1, antesB + 1);
  }

  private void consultarPerfil(TipoPerfil tipo, UUID persona) throws Exception {
    mvc.perform(
            get("/v1/personas")
                .with(usuario(tenantA))
                .param("filtro[id]", persona.toString())
                .param("filtro[rol]", tipo.rol))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.elementos[0].id").value(persona.toString()));
    mvc.perform(
            get("/v1/personas")
                .with(usuario(tenantB))
                .param("filtro[id]", persona.toString())
                .param("filtro[rol]", tipo.rol))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.elementos.length()").value(0));
  }

  private org.springframework.test.web.servlet.ResultActions putPerfil(
      TipoPerfil tipo, UUID persona, UUID tenant, String codigo) throws Exception {
    MockHttpServletRequestBuilder solicitud =
        put("/v1/personas/{id}/perfiles/" + tipo.ruta, persona).with(usuario(tenant));
    if (tipo != TipoPerfil.REPRESENTANTE) {
      solicitud
          .contentType(MediaType.APPLICATION_JSON)
          .content("{\"codigoInstitucional\":\"" + codigo + "\"}");
    }
    return mvc.perform(solicitud);
  }

  private org.springframework.test.web.servlet.ResultActions asociar(
      UUID tenant, UUID estudiante, UUID representante) throws Exception {
    return mvc.perform(
        post("/v1/personas/{id}/representantes", estudiante)
            .with(usuario(tenant))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"representanteId\":\"" + representante + "\",\"tipo\":\"MADRE\"}"));
  }

  private org.springframework.test.web.servlet.ResultActions consultarVinculos(UUID tenant, UUID id)
      throws Exception {
    return mvc.perform(get("/v1/personas/{id}/representantes", id).with(usuario(tenant)));
  }

  private Par prepararVinculos() {
    UUID estudianteA = persona(tenantA);
    UUID representanteA = persona(tenantA);
    UUID estudianteB = persona(tenantB);
    UUID representanteB = persona(tenantB);
    TenantContext.set(tenantA);
    perfiles.guardar(PerfilEstudiante.registrar(estudianteA, "EST-A"));
    perfiles.guardar(PerfilRepresentante.registrar(representanteA));
    TenantContext.set(tenantB);
    perfiles.guardar(PerfilEstudiante.registrar(estudianteB, "EST-B"));
    perfiles.guardar(PerfilRepresentante.registrar(representanteB));
    return new Par(estudianteA, representanteA, estudianteB, representanteB);
  }

  private UUID persona(UUID tenant) {
    TenantContext.set(tenant);
    UUID id = UUID.randomUUID();
    personas.crear(Persona.registrar(id, new byte[] {1, 2}));
    return id;
  }

  private void assertVinculosVacios(Par par) {
    TenantContext.set(tenantA);
    assertThat(vinculos.porEstudiante(par.estudianteA())).isEmpty();
    TenantContext.set(tenantB);
    assertThat(vinculos.porEstudiante(par.estudianteB())).isEmpty();
  }

  private void assertSinEventos(int antesA, int antesB) {
    assertThat(consultas.eventos(tenantA)).isEqualTo(antesA);
    assertThat(consultas.eventos(tenantB)).isEqualTo(antesB);
  }

  private record Par(
      UUID estudianteA, UUID representanteA, UUID estudianteB, UUID representanteB) {}

  private enum TipoPerfil {
    ESTUDIANTE(
        "estudiante",
        "ESTUDIANTE",
        "LOCAL",
        "select codigo_institucional from perfil_estudiante where persona_id = ?"),
    DOCENTE(
        "docente",
        "DOCENTE",
        "LOCAL",
        "select codigo_institucional from perfil_docente where persona_id = ?"),
    REPRESENTANTE(
        "representante",
        "REPRESENTANTE",
        "ACTIVO",
        "select estado from perfil_representante where persona_id = ?");

    private final String ruta;
    private final String rol;
    private final String valorLocal;
    private final String sql;

    TipoPerfil(String ruta, String rol, String valorLocal, String sql) {
      this.ruta = ruta;
      this.rol = rol;
      this.valorLocal = valorLocal;
      this.sql = sql;
    }
  }
}

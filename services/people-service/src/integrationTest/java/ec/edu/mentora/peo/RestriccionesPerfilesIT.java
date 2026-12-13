package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.peo.domain.PerfilDocente;
import ec.edu.mentora.peo.domain.PerfilEstudiante;
import ec.edu.mentora.peo.domain.Persona;
import ec.edu.mentora.peo.infrastructure.PerfilesJdbcAdapter;
import ec.edu.mentora.peo.infrastructure.PersonaCommandsJdbcAdapter;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

@PruebaDeIntegracion
@TestPropertySource(properties = "spring.datasource.hikari.maximum-pool-size=4")
class RestriccionesPerfilesIT {
  @Autowired private PersonaCommandsJdbcAdapter personas;
  @Autowired private PerfilesJdbcAdapter perfiles;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private TransactionTemplate transaccion;
  private final UUID tenant = UUID.randomUUID();

  @AfterEach
  void limpiar() {
    TenantContext.clear();
  }

  @Test
  void codigoEsUnicoPorInstitucionYTipoDePerfil() {
    for (Tipo tipo : Tipo.values()) {
      TenantContext.set(tenant);
      UUID primera = persona();
      UUID segunda = persona();
      guardar(tipo, primera, "CODIGO");
      assertThatThrownBy(() -> guardar(tipo, segunda, "CODIGO"))
          .isInstanceOf(DataIntegrityViolationException.class);
      assertThat(codigos(tipo, tenant, primera)).containsExactly("CODIGO");
      assertThat(codigos(tipo, tenant, segunda)).isEmpty();
      guardar(tipo, segunda, "OTRO");
      assertThatThrownBy(() -> guardar(tipo, segunda, "CODIGO"))
          .isInstanceOf(DataIntegrityViolationException.class);
      assertThat(codigos(tipo, tenant, segunda)).containsExactly("OTRO");
      UUID otraInstitucion = UUID.randomUUID();
      TenantContext.set(otraInstitucion);
      UUID otraPersona = persona();
      guardar(tipo, otraPersona, "CODIGO");
      assertThat(codigos(tipo, otraInstitucion, otraPersona)).containsExactly("CODIGO");
    }
  }

  @Test
  void codigoPuedeCoincidirEntreTablasDePerfil() {
    TenantContext.set(tenant);
    UUID estudiante = persona();
    UUID docente = persona();
    guardar(Tipo.ESTUDIANTE, estudiante, "COMPARTIDO");
    guardar(Tipo.DOCENTE, docente, "COMPARTIDO");
    assertThat(codigos(Tipo.ESTUDIANTE, tenant, estudiante)).containsExactly("COMPARTIDO");
    assertThat(codigos(Tipo.DOCENTE, tenant, docente)).containsExactly("COMPARTIDO");
  }

  @Test
  void insercionesConcurrentesNoDuplicanCodigo() throws Exception {
    for (Tipo tipo : Tipo.values()) {
      TenantContext.set(tenant);
      UUID primera = persona();
      UUID segunda = persona();
      String codigo = "CARRERA-" + tipo.name();
      assertThat(
              CompetenciaRestriccionPrueba.ejecutar(
                  tenant,
                  () -> guardar(tipo, primera, codigo),
                  () -> guardar(tipo, segunda, codigo)))
          .containsExactlyInAnyOrder(true, false);
      assertThat(codigos(tipo, tenant, primera).size() + codigos(tipo, tenant, segunda).size())
          .isEqualTo(1);
    }
  }

  private UUID persona() {
    UUID id = UUID.randomUUID();
    personas.crear(Persona.registrar(id, new byte[] {1}));
    return id;
  }

  private void guardar(Tipo tipo, UUID id, String codigo) {
    switch (tipo) {
      case ESTUDIANTE -> perfiles.guardar(PerfilEstudiante.registrar(id, codigo));
      case DOCENTE -> perfiles.guardar(PerfilDocente.registrar(id, codigo));
    }
  }

  private List<String> codigos(Tipo tipo, UUID institucion, UUID persona) {
    return Objects.requireNonNull(
        transaccion.execute(
            estado -> {
              jdbc.queryForObject(
                  "select set_config('app.tenant_id', ?, true)",
                  String.class,
                  institucion.toString());
              String sql =
                  switch (tipo) {
                    case ESTUDIANTE ->
                        "select codigo_institucional from perfil_estudiante where persona_id = ?";
                    case DOCENTE ->
                        "select codigo_institucional from perfil_docente where persona_id = ?";
                  };
              return jdbc.queryForList(sql, String.class, persona);
            }));
  }

  private enum Tipo {
    ESTUDIANTE,
    DOCENTE
  }
}

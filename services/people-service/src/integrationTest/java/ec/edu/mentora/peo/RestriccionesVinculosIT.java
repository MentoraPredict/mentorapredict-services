package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.peo.domain.PerfilEstudiante;
import ec.edu.mentora.peo.domain.PerfilRepresentante;
import ec.edu.mentora.peo.domain.Persona;
import ec.edu.mentora.peo.domain.VinculoEstudianteRepresentante;
import ec.edu.mentora.peo.domain.VinculoEstudianteRepresentante.TipoVinculo;
import ec.edu.mentora.peo.infrastructure.PerfilesJdbcAdapter;
import ec.edu.mentora.peo.infrastructure.PersonaCommandsJdbcAdapter;
import ec.edu.mentora.peo.infrastructure.VinculosJdbcAdapter;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.TestPropertySource;

@PruebaDeIntegracion
@TestPropertySource(properties = "spring.datasource.hikari.maximum-pool-size=4")
class RestriccionesVinculosIT {
  @Autowired private PersonaCommandsJdbcAdapter personas;
  @Autowired private PerfilesJdbcAdapter perfiles;
  @Autowired private VinculosJdbcAdapter vinculos;
  private final UUID tenant = UUID.randomUUID();

  @AfterEach
  void limpiar() {
    TenantContext.clear();
  }

  @Test
  void unPrincipalYVariosNoPrincipalesConservanDatosAnteConflictos() {
    TenantContext.set(tenant);
    UUID estudiante = estudiante(UUID.randomUUID());
    UUID principal = representante();
    UUID segundo = representante();
    UUID tercero = representante();
    guardar(estudiante, principal, true);
    guardar(estudiante, segundo, false);
    guardar(estudiante, tercero, false);
    assertThatThrownBy(() -> guardar(estudiante, segundo, true))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThat(vinculos.porEstudiante(estudiante))
        .containsExactlyInAnyOrder(
            vinculo(estudiante, principal, true),
            vinculo(estudiante, segundo, false),
            vinculo(estudiante, tercero, false));
  }

  @Test
  void principalEsIndependientePorEstudianteEInstitucion() {
    TenantContext.set(tenant);
    UUID id = UUID.randomUUID();
    UUID primero = estudiante(id);
    UUID segundo = estudiante(UUID.randomUUID());
    guardar(primero, representante(), true);
    guardar(segundo, representante(), true);
    assertThat(vinculos.porEstudiante(primero)).hasSize(1);
    assertThat(vinculos.porEstudiante(segundo)).hasSize(1);
    TenantContext.set(UUID.randomUUID());
    UUID mismoIdOtraInstitucion = estudiante(id);
    guardar(mismoIdOtraInstitucion, representante(), true);
    assertThat(vinculos.porEstudiante(mismoIdOtraInstitucion))
        .singleElement()
        .satisfies(registro -> assertThat(registro.principal()).isTrue());
  }

  @Test
  void insercionesConcurrentesNoCreanDosPrincipales() throws Exception {
    TenantContext.set(tenant);
    UUID estudiante = estudiante(UUID.randomUUID());
    UUID primero = representante();
    UUID segundo = representante();
    assertThat(
            CompetenciaRestriccionPrueba.ejecutar(
                tenant,
                () -> guardar(estudiante, primero, true),
                () -> guardar(estudiante, segundo, true)))
        .containsExactlyInAnyOrder(true, false);
    assertThat(vinculos.porEstudiante(estudiante))
        .singleElement()
        .satisfies(registro -> assertThat(registro.principal()).isTrue());
  }

  private UUID estudiante(UUID id) {
    personas.crear(Persona.registrar(id, new byte[] {1}));
    perfiles.guardar(PerfilEstudiante.registrar(id, "E-" + id));
    return id;
  }

  private UUID representante() {
    UUID id = UUID.randomUUID();
    personas.crear(Persona.registrar(id, new byte[] {2}));
    perfiles.guardar(PerfilRepresentante.registrar(id));
    return id;
  }

  private void guardar(UUID estudiante, UUID representante, boolean principal) {
    vinculos.guardar(vinculo(estudiante, representante, principal));
  }

  private VinculoEstudianteRepresentante vinculo(
      UUID estudiante, UUID representante, boolean principal) {
    return new VinculoEstudianteRepresentante(
        estudiante, representante, TipoVinculo.MADRE, principal);
  }
}

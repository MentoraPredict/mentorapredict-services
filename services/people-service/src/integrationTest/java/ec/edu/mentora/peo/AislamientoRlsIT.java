package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.peo.domain.DatosPersonalesCifrados;
import ec.edu.mentora.peo.domain.EstadoPerfil;
import ec.edu.mentora.peo.domain.EstadoPersona;
import ec.edu.mentora.peo.domain.Persona;
import ec.edu.mentora.peo.domain.PerfilEstudiante;
import ec.edu.mentora.peo.domain.PerfilRepresentante;
import ec.edu.mentora.peo.domain.VinculoEstudianteRepresentante;
import ec.edu.mentora.peo.infrastructure.PersonaJdbcRepository;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.springframework.dao.DataAccessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@PruebaDeIntegracion
class AislamientoRlsIT {
  @Autowired PersonaJdbcRepository personas;
  @Autowired Flyway flyway;
  private final UUID persona = UUID.randomUUID();
  private final UUID tenantA = UUID.randomUUID();
  private final UUID tenantB = UUID.randomUUID();

  @AfterEach
  void limpiarTenant() {
    TenantContext.clear();
  }

  @Test
  void datosSoloSonVisiblesParaElTenantActual() {
    TenantContext.set(tenantA);
    personas.guardar(new Persona(persona, new DatosPersonalesCifrados(new byte[] {1, 2, 3}), EstadoPersona.ACTIVA));
    assertThat(personas.buscar(persona)).isPresent();

    TenantContext.set(tenantB);
    assertThat(personas.buscar(persona)).isEmpty();
  }

  @Test
  void flywayInstalaElEsquemaYPoliticasRls() {
    assertThat(flyway.info().applied()).hasSize(1);
    assertThat(flyway.info().pending()).isEmpty();
  }

  @Test
  void repositorioFallaSinTenantAutenticado() {
    assertThatThrownBy(() -> personas.buscar(persona)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void vinculoFamiliarExigePerfilesRelacionadosYRespetaTenant() {
    TenantContext.set(tenantA);
    UUID estudiante = UUID.randomUUID();
    UUID representante = UUID.randomUUID();
    personas.guardar(new Persona(estudiante, new DatosPersonalesCifrados(new byte[] {1}), EstadoPersona.ACTIVA));
    personas.guardar(new Persona(representante, new DatosPersonalesCifrados(new byte[] {2}), EstadoPersona.ACTIVA));
    personas.guardarPerfil(new PerfilEstudiante(estudiante, "ALU-1", EstadoPerfil.ACTIVO));
    personas.guardarPerfil(new PerfilRepresentante(representante, EstadoPerfil.ACTIVO));
    personas.guardarVinculo(
        new VinculoEstudianteRepresentante(
            estudiante, representante, VinculoEstudianteRepresentante.TipoVinculo.TUTOR_LEGAL, true));

    TenantContext.set(tenantB);
    assertThatThrownBy(
            () ->
                personas.guardarVinculo(
                    new VinculoEstudianteRepresentante(
                        estudiante, representante, VinculoEstudianteRepresentante.TipoVinculo.TUTOR_LEGAL, true)))
        .isInstanceOf(DataAccessException.class);
  }
}

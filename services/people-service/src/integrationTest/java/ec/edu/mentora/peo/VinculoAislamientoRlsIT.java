package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.peo.domain.PerfilEstudiante;
import ec.edu.mentora.peo.domain.PerfilRepresentante;
import ec.edu.mentora.peo.domain.Persona;
import ec.edu.mentora.peo.domain.VinculoEstudianteRepresentante;
import ec.edu.mentora.peo.infrastructure.PerfilesJdbcAdapter;
import ec.edu.mentora.peo.infrastructure.PersonaCommandsJdbcAdapter;
import ec.edu.mentora.peo.infrastructure.VinculosJdbcAdapter;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;

@PruebaDeIntegracion
class VinculoAislamientoRlsIT {
  @Autowired private PersonaCommandsJdbcAdapter comandos;
  @Autowired private PerfilesJdbcAdapter perfiles;
  @Autowired private VinculosJdbcAdapter vinculos;
  private final UUID tenantA = UUID.randomUUID();
  private final UUID tenantB = UUID.randomUUID();

  @AfterEach
  void limpiarTenant() {
    TenantContext.clear();
  }

  @Test
  void impideRelacionarPerfilesDeInstitucionesDistintas() {
    UUID estudiante = UUID.randomUUID();
    UUID representante = UUID.randomUUID();
    TenantContext.set(tenantA);
    comandos.crear(Persona.registrar(estudiante, new byte[] {1}));
    perfiles.guardar(PerfilEstudiante.registrar(estudiante, "ALU-2"));
    TenantContext.set(tenantB);
    comandos.crear(Persona.registrar(representante, new byte[] {2}));
    perfiles.guardar(PerfilRepresentante.registrar(representante));

    TenantContext.set(tenantA);
    assertThatThrownBy(
            () ->
                vinculos.guardar(
                    new VinculoEstudianteRepresentante(
                        estudiante,
                        representante,
                        VinculoEstudianteRepresentante.TipoVinculo.TUTOR_LEGAL,
                        true)))
        .isInstanceOf(DataAccessException.class);
    assertThat(vinculos.porEstudiante(estudiante)).isEmpty();
  }

  @Test
  void vinculoFamiliarExigePerfilesRelacionadosYRespetaTenant() {
    TenantContext.set(tenantA);
    UUID estudiante = UUID.randomUUID();
    UUID representante = UUID.randomUUID();
    comandos.crear(Persona.registrar(estudiante, new byte[] {1}));
    comandos.crear(Persona.registrar(representante, new byte[] {2}));
    perfiles.guardar(PerfilEstudiante.registrar(estudiante, "ALU-1"));
    perfiles.guardar(PerfilRepresentante.registrar(representante));
    vinculos.guardar(
        new VinculoEstudianteRepresentante(
            estudiante,
            representante,
            VinculoEstudianteRepresentante.TipoVinculo.TUTOR_LEGAL,
            true));

    TenantContext.set(tenantB);
    assertThatThrownBy(
            () ->
                vinculos.guardar(
                    new VinculoEstudianteRepresentante(
                        estudiante,
                        representante,
                        VinculoEstudianteRepresentante.TipoVinculo.TUTOR_LEGAL,
                        true)))
        .isInstanceOf(DataAccessException.class);
  }
}

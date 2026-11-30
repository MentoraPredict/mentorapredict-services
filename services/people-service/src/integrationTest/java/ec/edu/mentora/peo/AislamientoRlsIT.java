package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.peo.domain.DatosPersonalesCifrados;
import ec.edu.mentora.peo.domain.EstadoPerfil;
import ec.edu.mentora.peo.domain.EstadoPersona;
import ec.edu.mentora.peo.domain.PerfilEstudiante;
import ec.edu.mentora.peo.domain.PerfilRepresentante;
import ec.edu.mentora.peo.domain.Persona;
import ec.edu.mentora.peo.domain.VinculoEstudianteRepresentante;
import ec.edu.mentora.peo.infrastructure.PerfilesJdbcAdapter;
import ec.edu.mentora.peo.infrastructure.PersonaCommandsJdbcAdapter;
import ec.edu.mentora.peo.infrastructure.PersonaQueriesJdbcAdapter;
import ec.edu.mentora.peo.infrastructure.VinculosJdbcAdapter;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

@PruebaDeIntegracion
class AislamientoRlsIT {
  @Autowired private PersonaCommandsJdbcAdapter comandos;
  @Autowired private PersonaQueriesJdbcAdapter consultas;
  @Autowired private PerfilesJdbcAdapter perfiles;
  @Autowired private VinculosJdbcAdapter vinculos;
  @Autowired private Flyway flyway;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private TransactionTemplate transaccion;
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
    comandos.crear(
        new Persona(
            persona, new DatosPersonalesCifrados(new byte[] {1, 2, 3}), EstadoPersona.ACTIVA));
    assertThat(consultas.buscar(persona)).isPresent();

    TenantContext.set(tenantB);
    assertThat(consultas.buscar(persona)).isEmpty();
  }

  @Test
  void flywayInstalaElEsquemaYPoliticasRls() {
    assertThat(flyway.info().applied()).hasSize(3);
    assertThat(flyway.info().pending()).isEmpty();
    assertThat(
            jdbc.queryForObject(
                "select relrowsecurity and relforcerowsecurity from pg_class where relname = 'outbox_evento'",
                Boolean.class))
        .isTrue();
  }

  @Test
  void repositorioFallaSinTenantAutenticado() {
    assertThatThrownBy(() -> consultas.buscar(persona)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void sqlDirectoConRolAplicacionNoLeeNiModificaOtraInstitucion() {
    TenantContext.set(tenantA);
    comandos.crear(
        new Persona(persona, new DatosPersonalesCifrados(new byte[] {4, 5}), EstadoPersona.ACTIVA));

    assertThat(cuentaPersonaComo(tenantB)).isZero();
    assertThat(modificaPersonaComo(tenantB)).isZero();
    assertThat(cuentaPersonaComo(tenantA)).isEqualTo(1);
  }

  @Test
  void rolAplicacionNoPuedeConsultarOutboxDirectamente() {
    assertThatThrownBy(() -> jdbc.queryForList("select payload from outbox_evento"))
        .isInstanceOf(DataAccessException.class);
    assertThatThrownBy(
            () -> jdbc.update("update outbox_evento set published_at = current_timestamp"))
        .isInstanceOf(DataAccessException.class);
  }

  @Test
  void vinculoFamiliarExigePerfilesRelacionadosYRespetaTenant() {
    TenantContext.set(tenantA);
    UUID estudiante = UUID.randomUUID();
    UUID representante = UUID.randomUUID();
    comandos.crear(
        new Persona(estudiante, new DatosPersonalesCifrados(new byte[] {1}), EstadoPersona.ACTIVA));
    comandos.crear(
        new Persona(
            representante, new DatosPersonalesCifrados(new byte[] {2}), EstadoPersona.ACTIVA));
    perfiles.guardar(new PerfilEstudiante(estudiante, "ALU-1", EstadoPerfil.ACTIVO));
    perfiles.guardar(new PerfilRepresentante(representante, EstadoPerfil.ACTIVO));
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

  private int cuentaPersonaComo(UUID tenant) {
    return transaccion.execute(
        status -> {
          jdbc.queryForObject(
              "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
          return java.util.Objects.requireNonNull(
              jdbc.queryForObject(
                  "select count(*) from persona where id = ?", Integer.class, persona));
        });
  }

  private int modificaPersonaComo(UUID tenant) {
    return transaccion.execute(
        status -> {
          jdbc.queryForObject(
              "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
          return jdbc.update("update persona set estado = 'INACTIVA' where id = ?", persona);
        });
  }
}

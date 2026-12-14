package ec.edu.mentora.classroom;

import static ec.edu.mentora.classroom.MensajesAul.abierto;
import static ec.edu.mentora.classroom.MensajesAul.anulada;
import static ec.edu.mentora.classroom.MensajesAul.cerrado;
import static ec.edu.mentora.classroom.MensajesAul.distributivo;
import static ec.edu.mentora.classroom.MensajesAul.horario;
import static ec.edu.mentora.classroom.MensajesAul.matricula;
import static ec.edu.mentora.classroom.MensajesAul.persona;
import static ec.edu.mentora.classroom.MensajesAul.sobre;
import static ec.edu.mentora.classroom.MensajesAul.traslado;
import static ec.edu.mentora.classroom.MensajesAul.vinculoCreado;
import static ec.edu.mentora.classroom.MensajesAul.vinculoRevocado;
import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.classroom.application.evento.ConsumidorDistributivo;
import ec.edu.mentora.classroom.application.evento.ConsumidorHorario;
import ec.edu.mentora.classroom.application.evento.ConsumidorMatricula;
import ec.edu.mentora.classroom.application.evento.ConsumidorPeriodo;
import ec.edu.mentora.classroom.application.evento.ConsumidorPersona;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/** End-to-end checks of the Module A/B consumers against PostgreSQL with the real RLS policies. */
@SpringBootTest(properties = "spring.kafka.listener.auto-startup=false")
@ContextConfiguration(initializers = AulEventosIT.PostgresInitializer.class)
class AulEventosIT {

  private static final Instant T0 = Instant.parse("2026-09-01T12:00:00Z");
  private static final Instant T1 = Instant.parse("2026-09-02T12:00:00Z");

  @Autowired private JdbcTemplate jdbc;
  @Autowired private ConsumidorPersona personas;
  @Autowired private ConsumidorMatricula matriculas;
  @Autowired private ConsumidorDistributivo distributivos;
  @Autowired private ConsumidorPeriodo periodos;
  @Autowired private ConsumidorHorario horarios;

  @Test
  void aDuplicatePersonEventCreatesNoSecondRow() {
    UUID tenant = UUID.randomUUID();
    UUID evento = UUID.randomUUID();
    UUID persona = UUID.randomUUID();
    String mensaje = sobre(tenant, evento, "EVT-PEO-PersonaActualizada", T0, persona(persona));

    assertThat(personas.consumir(mensaje)).isTrue();
    assertThat(personas.consumir(mensaje)).isFalse();

    assertThat(contar(tenant, "select count(*) from aul.persona_local")).isEqualTo(1);
  }

  @Test
  void anEnrollmentThatArrivesBeforeItsClassroomIsAppliedWhenItExists() {
    UUID tenant = UUID.randomUUID();
    UUID paralelo = UUID.randomUUID();
    UUID estudiante = UUID.randomUUID();
    UUID anio = UUID.randomUUID();

    assertThat(
            matriculas.consumir(
                sobre(
                    tenant,
                    UUID.randomUUID(),
                    "EVT-ENR-MatriculaConfirmada",
                    T0,
                    matricula(estudiante, paralelo))))
        .isTrue();
    assertThat(contar(tenant, "select count(*) from aul.aula")).isZero();

    String distributivo =
        sobre(
            tenant,
            UUID.randomUUID(),
            "EVT-ACA-DistributivoPublicado",
            T0,
            distributivo(anio, paralelo, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()));

    assertThat(distributivos.consumir(distributivo)).isTrue();
    assertThat(contar(tenant, "select count(*) from aul.aula")).isEqualTo(3);
    assertThat(contar(tenant, "select count(*) from aul.docente_aula where titular")).isEqualTo(3);
    assertThat(contar(tenant, "select count(*) from aul.miembro_aula where estado = 'ACTIVO'"))
        .isEqualTo(6);

    assertThat(distributivos.consumir(distributivo)).isFalse();
    assertThat(contar(tenant, "select count(*) from aul.aula")).isEqualTo(3);
    assertThat(contar(tenant, "select count(*) from aul.miembro_aula")).isEqualTo(6);
  }

  @Test
  void aCancelledEnrollmentLeavesTheStudentList() {
    UUID tenant = UUID.randomUUID();
    UUID paralelo = UUID.randomUUID();
    UUID estudiante = UUID.randomUUID();
    confirmarConAula(tenant, paralelo, estudiante);

    assertThat(
            matriculas.consumir(
                sobre(
                    tenant,
                    UUID.randomUUID(),
                    "EVT-ENR-MatriculaAnulada",
                    T1,
                    anulada(estudiante, paralelo))))
        .isTrue();

    assertThat(activos(tenant, estudiante)).isZero();
    assertThat(contar(tenant, "select count(*) from aul.miembro_aula")).isEqualTo(2);
  }

  @Test
  void aTransferRemovesTheStudentFromTheOldSectionAndAddsItToTheNewOne() {
    UUID tenant = UUID.randomUUID();
    UUID anterior = UUID.randomUUID();
    UUID nuevo = UUID.randomUUID();
    UUID estudiante = UUID.randomUUID();
    confirmarConAula(tenant, anterior, estudiante);
    distributivos.consumir(
        sobre(
            tenant,
            UUID.randomUUID(),
            "EVT-ACA-DistributivoPublicado",
            T0,
            distributivo(UUID.randomUUID(), nuevo, UUID.randomUUID())));

    assertThat(
            matriculas.consumir(
                sobre(
                    tenant,
                    UUID.randomUUID(),
                    "EVT-ENR-TrasladoCompletado",
                    T1,
                    traslado(estudiante, anterior, nuevo))))
        .isTrue();

    assertThat(activos(tenant, estudiante)).isEqualTo(1);
    assertThat(
            contar(
                tenant,
                "select count(*) from aul.miembro_aula m join aul.aula a on a.id = m.aula_id"
                    + " where m.usuario_id = ? and m.estado = 'ACTIVO' and a.paralelo_id = ?",
                estudiante,
                anterior))
        .isZero();
  }

  @Test
  void aLateCancellationNeverUndoesANewerConfirmation() {
    UUID tenant = UUID.randomUUID();
    UUID paralelo = UUID.randomUUID();
    UUID estudiante = UUID.randomUUID();
    confirmarConAula(tenant, paralelo, estudiante);

    assertThat(
            matriculas.consumir(
                sobre(
                    tenant,
                    UUID.randomUUID(),
                    "EVT-ENR-MatriculaAnulada",
                    T0,
                    anulada(estudiante, paralelo))))
        .isTrue();

    assertThat(activos(tenant, estudiante)).isEqualTo(1);
  }

  @Test
  void aPeriodOpensAndClosesItsClassroomsAndAScheduleKeepsItsVersions() {
    UUID tenant = UUID.randomUUID();
    UUID paralelo = UUID.randomUUID();
    UUID anio = UUID.randomUUID();
    distributivos.consumir(
        sobre(
            tenant,
            UUID.randomUUID(),
            "EVT-ACA-DistributivoPublicado",
            T0,
            distributivo(anio, paralelo, UUID.randomUUID())));

    UUID periodo = UUID.randomUUID();
    assertThat(
            periodos.consumir(
                sobre(
                    tenant,
                    UUID.randomUUID(),
                    "EVT-ACA-PeriodoCerrado",
                    T0,
                    cerrado(periodo, anio))))
        .isTrue();
    assertThat(estadoAula(tenant, paralelo)).isEqualTo("ARCHIVADA");

    assertThat(
            periodos.consumir(
                sobre(
                    tenant,
                    UUID.randomUUID(),
                    "EVT-ACA-PeriodoAbierto",
                    T1,
                    abierto(periodo, anio))))
        .isTrue();
    assertThat(estadoAula(tenant, paralelo)).isEqualTo("ACTIVA");

    String horario =
        sobre(tenant, UUID.randomUUID(), "EVT-ACA-HorarioPublicado", T1, horario(paralelo));
    assertThat(horarios.consumir(horario)).isTrue();
    assertThat(horarios.consumir(horario)).isFalse();
    assertThat(contar(tenant, "select count(*) from aul.horario_local")).isEqualTo(1);
  }

  @Test
  void aRevokedRepresentativeLinkStopsBeingCurrent() {
    UUID tenant = UUID.randomUUID();
    UUID vinculo = UUID.randomUUID();
    UUID representante = UUID.randomUUID();
    UUID estudiante = UUID.randomUUID();

    assertThat(
            personas.consumir(
                sobre(
                    tenant,
                    UUID.randomUUID(),
                    "EVT-PEO-VinculoRepresentanteCreado",
                    T0,
                    vinculoCreado(vinculo, representante, estudiante))))
        .isTrue();
    assertThat(vigente(tenant, vinculo)).isTrue();

    assertThat(
            personas.consumir(
                sobre(
                    tenant,
                    UUID.randomUUID(),
                    "EVT-PEO-VinculoRepresentanteRevocado",
                    T1,
                    vinculoRevocado(vinculo, representante, estudiante))))
        .isTrue();
    assertThat(vigente(tenant, vinculo)).isFalse();
    assertThat(contar(tenant, "select count(*) from aul.representante_estudiante")).isEqualTo(1);
  }

  private void confirmarConAula(UUID tenant, UUID paralelo, UUID estudiante) {
    matriculas.consumir(
        sobre(
            tenant,
            UUID.randomUUID(),
            "EVT-ENR-MatriculaConfirmada",
            T0,
            matricula(estudiante, paralelo)));
    distributivos.consumir(
        sobre(
            tenant,
            UUID.randomUUID(),
            "EVT-ACA-DistributivoPublicado",
            T0,
            distributivo(UUID.randomUUID(), paralelo, UUID.randomUUID())));
  }

  private long activos(UUID tenant, UUID estudiante) {
    return contar(
        tenant,
        "select count(*) from aul.miembro_aula where usuario_id = ? and estado = 'ACTIVO'",
        estudiante);
  }

  private String estadoAula(UUID tenant, UUID paralelo) {
    return texto(
        tenant, "select estado from aul.aula where paralelo_id = ? order by id limit 1", paralelo);
  }

  private boolean vigente(UUID tenant, UUID vinculo) {
    return Boolean.TRUE.equals(
        unico(
            tenant,
            "select vigente from aul.representante_estudiante where vinculo_id = ?",
            vinculo));
  }

  private long contar(UUID tenant, String sql, Object... argumentos) {
    return enTenant(
        tenant,
        connection -> {
          try (PreparedStatement statement = preparar(connection, sql, argumentos);
              ResultSet result = statement.executeQuery()) {
            result.next();
            return result.getLong(1);
          }
        });
  }

  private String texto(UUID tenant, String sql, Object... argumentos) {
    return enTenant(
        tenant,
        connection -> {
          try (PreparedStatement statement = preparar(connection, sql, argumentos);
              ResultSet result = statement.executeQuery()) {
            result.next();
            return result.getString(1);
          }
        });
  }

  private Object unico(UUID tenant, String sql, Object... argumentos) {
    return enTenant(
        tenant,
        connection -> {
          try (PreparedStatement statement = preparar(connection, sql, argumentos);
              ResultSet result = statement.executeQuery()) {
            result.next();
            return result.getObject(1);
          }
        });
  }

  private static PreparedStatement preparar(Connection connection, String sql, Object... argumentos)
      throws SQLException {
    PreparedStatement statement = connection.prepareStatement(sql);
    try {
      for (int i = 0; i < argumentos.length; i++) {
        statement.setObject(i + 1, argumentos[i]);
      }
      return statement;
    } catch (SQLException | RuntimeException exception) {
      statement.close();
      throw exception;
    }
  }

  private <T> T enTenant(UUID tenant, ConnectionCallback<T> callback) {
    return jdbc.execute(
        (ConnectionCallback<T>)
            connection -> {
              connection.setAutoCommit(false);
              try (PreparedStatement statement =
                  connection.prepareStatement("select set_config('app.tenant_id', ?, true)")) {
                statement.setString(1, tenant.toString());
                statement.execute();
              }
              try {
                T result = callback.doInConnection(connection);
                connection.commit();
                return result;
              } catch (SQLException | RuntimeException exception) {
                connection.rollback();
                throw exception;
              } finally {
                connection.setAutoCommit(true);
              }
            });
  }

  /** Starts PostgreSQL 16 with the same roles as the local environment. */
  static final class PostgresInitializer
      implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final PostgreSQLContainer POSTGRES =
        new PostgreSQLContainer("postgres:16-alpine")
            .withDatabaseName("classroom")
            .withCopyFileToContainer(
                MountableFile.forHostPath(
                    Path.of("../../infra/local/classroom-postgres/01-roles.sql")),
                "/docker-entrypoint-initdb.d/01-roles.sql");

    @Override
    public void initialize(ConfigurableApplicationContext context) {
      POSTGRES.start();
      TestPropertyValues.of(
              "DB_URL=" + POSTGRES.getJdbcUrl(),
              "DB_USER=svc_app",
              "DB_PASSWORD=svc_app",
              "DB_MIGRATION_USER=svc_migrator",
              "DB_MIGRATION_PASSWORD=svc_migrator")
          .applyTo(context);
    }
  }
}

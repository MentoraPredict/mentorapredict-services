package ec.edu.mentora.classroom;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.classroom.application.evento.TopicoAul;
import ec.edu.mentora.classroom.application.port.out.FuenteReplay;
import ec.edu.mentora.classroom.application.proyeccion.MensajeReplay;
import ec.edu.mentora.classroom.application.replay.ReplayAul;
import ec.edu.mentora.classroom.application.replay.ResultadoReplay;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/** Replays one hundred events twice and checks that the second pass applies nothing. */
@SpringBootTest(properties = "spring.kafka.listener.auto-startup=false")
@ContextConfiguration(initializers = AulReplayIT.PostgresInitializer.class)
@Import(AulReplayIT.FuenteFalsa.class)
class AulReplayIT {

  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final int TOTAL = 100;

  @Autowired private ReplayAul replay;
  @Autowired private JdbcTemplate jdbc;

  @Test
  void replayingOneHundredEventsTwiceKeepsTheSameStateWithoutDuplicates() {
    ResultadoReplay primera = replay.reproducir(TopicoAul.PERSONA, 0, 0, TOTAL - 1L);
    ResultadoReplay segunda = replay.reproducir(TopicoAul.PERSONA, 0, 0, TOTAL - 1L);

    assertThat(primera.leidos()).isEqualTo(TOTAL);
    assertThat(primera.aplicados()).isEqualTo(TOTAL);
    assertThat(segunda.leidos()).isEqualTo(TOTAL);
    assertThat(segunda.aplicados()).isZero();
    assertThat(contar("select count(*) from aul.persona_local")).isEqualTo(TOTAL);
    assertThat(contar("select count(*) from aul.inbox")).isEqualTo(TOTAL);
  }

  private long contar(String sql) {
    return jdbc.execute(
        (ConnectionCallback<Long>)
            connection -> {
              connection.setAutoCommit(false);
              try (PreparedStatement tenant =
                  connection.prepareStatement("select set_config('app.tenant_id', ?, true)")) {
                tenant.setString(1, TENANT.toString());
                tenant.execute();
              }
              try (PreparedStatement statement = connection.prepareStatement(sql);
                  ResultSet result = statement.executeQuery()) {
                result.next();
                long total = result.getLong(1);
                connection.commit();
                return total;
              } catch (SQLException | RuntimeException exception) {
                connection.rollback();
                throw exception;
              } finally {
                connection.setAutoCommit(true);
              }
            });
  }

  /** Returns a fixed batch of one hundred person events, whatever range is requested. */
  @TestConfiguration
  static class FuenteFalsa {

    @Bean
    @Primary
    FuenteReplay fuenteReplay() {
      List<MensajeReplay> mensajes = new ArrayList<>(TOTAL);
      for (int i = 0; i < TOTAL; i++) {
        UUID persona = UUID.nameUUIDFromBytes(("persona-" + i).getBytes(StandardCharsets.UTF_8));
        UUID evento = UUID.nameUUIDFromBytes(("evento-" + i).getBytes(StandardCharsets.UTF_8));
        mensajes.add(
            new MensajeReplay(
                i,
                "{\"id\":\""
                    + evento
                    + "\",\"type\":\"EVT-PEO-PersonaActualizada\",\"tenantId\":\""
                    + TENANT
                    + "\",\"correlationId\":\"corr-"
                    + i
                    + "\",\"time\":\"2026-09-01T12:00:00Z\",\"data\":{\"personaId\":\""
                    + persona
                    + "\",\"nombreVisible\":\"Persona "
                    + i
                    + "\",\"version\":"
                    + (i + 1)
                    + "}}"));
      }
      return (topico, particion, desde, hasta) -> mensajes;
    }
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

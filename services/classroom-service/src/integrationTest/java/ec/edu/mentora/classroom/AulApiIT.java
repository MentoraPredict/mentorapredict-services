package ec.edu.mentora.classroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ec.edu.mentora.classroom.infrastructure.outbox.OutboxAulRelay;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** End-to-end checks of the classroom REST API, its rules and its outbox relay. */
@SuppressFBWarnings(
    value = "VA_FORMAT_STRING_USES_NEWLINE",
    justification = "The text block is a JSON request body, not a user-visible format string.")
@SpringBootTest(properties = "spring.kafka.listener.auto-startup=false")
@AutoConfigureMockMvc
@ContextConfiguration(initializers = AulApiIT.PostgresInitializer.class)
class AulApiIT {

  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final String TOPIC = OutboxAulRelay.TOPIC;

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private OutboxAulRelay relay;
  @MockitoBean private KafkaTemplate<String, String> kafka;

  @BeforeEach
  void prepararBroker() {
    when(kafka.send(anyString(), anyString(), anyString()))
        .thenReturn(CompletableFuture.<SendResult<String, String>>completedFuture(null));
  }

  @Test
  void creationIsIdempotentByKeyAndByNaturalKey() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID docente = UUID.randomUUID();
    UUID paralelo = UUID.randomUUID();
    UUID asignatura = UUID.randomUUID();

    MvcResult primera = crear(tenant, docente, "clave-1", paralelo, asignatura, "IDEMP-1");
    assertThat(primera.getResponse().getStatus()).isEqualTo(201);
    UUID aula = id(primera);

    MvcResult mismaClave = crear(tenant, docente, "clave-1", paralelo, asignatura, "IDEMP-1");
    assertThat(mismaClave.getResponse().getStatus()).isEqualTo(200);
    assertThat(id(mismaClave)).isEqualTo(aula);

    MvcResult otraClave = crear(tenant, docente, "clave-2", paralelo, asignatura, "IDEMP-2");
    assertThat(otraClave.getResponse().getStatus()).isEqualTo(200);
    assertThat(id(otraClave)).isEqualTo(aula);

    JsonNode listado = json(call(get("/v1/aulas").with(actor(tenant, docente, "DOC"))));
    assertThat(listado).hasSize(1);
    assertThat(listado.get(0).get("id").asString()).isEqualTo(aula.toString());
  }

  @Test
  void closedClassroomsRejectWritesAndKeepServingReads() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID docente = UUID.randomUUID();
    UUID estudiante = UUID.randomUUID();
    UUID aula = nuevaAula(tenant, docente, "clave-cierre", "CIERRE-1");

    assertThat(matricular(tenant, docente, aula, estudiante).getResponse().getStatus())
        .isEqualTo(201);

    MvcResult cierre =
        call(post("/v1/aulas/{id}/cierre", aula).with(actor(tenant, docente, "DOC")));
    assertThat(cierre.getResponse().getStatus()).isEqualTo(200);
    assertThat(json(cierre).get("estado").asString()).isEqualTo("ARCHIVADA");

    MvcResult segundoCierre =
        call(post("/v1/aulas/{id}/cierre", aula).with(actor(tenant, docente, "DOC")));
    assertThat(segundoCierre.getResponse().getStatus()).isEqualTo(200);
    assertThat(json(segundoCierre).get("estado").asString()).isEqualTo("ARCHIVADA");

    assertThat(
            call(get("/v1/aulas/{id}", aula).with(actor(tenant, docente, "DOC")))
                .getResponse()
                .getStatus())
        .isEqualTo(200);
    assertThat(
            call(get("/v1/aulas/{id}/miembros", aula).with(actor(tenant, docente, "DOC")))
                .getResponse()
                .getStatus())
        .isEqualTo(200);
    assertThat(matricular(tenant, docente, aula, UUID.randomUUID()).getResponse().getStatus())
        .isEqualTo(409);
    assertThat(
            call(delete("/v1/aulas/{id}/miembros/{estudiante}", aula, estudiante)
                    .with(actor(tenant, docente, "DOC")))
                .getResponse()
                .getStatus())
        .isEqualTo(409);
  }

  @Test
  void aStudentCanBeWithdrawnAndEnrolledAgain() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID docente = UUID.randomUUID();
    UUID estudiante = UUID.randomUUID();
    UUID aula = nuevaAula(tenant, docente, "clave-miembro", "MIEMBRO-1");

    assertThat(matricular(tenant, docente, aula, estudiante).getResponse().getStatus())
        .isEqualTo(201);
    assertThat(matricular(tenant, docente, aula, estudiante).getResponse().getStatus())
        .isEqualTo(200);

    MvcResult retiro =
        call(
            delete("/v1/aulas/{id}/miembros/{estudiante}", aula, estudiante)
                .with(actor(tenant, docente, "DOC")));
    assertThat(retiro.getResponse().getStatus()).isEqualTo(200);
    assertThat(json(retiro).get("estado").asString()).isEqualTo("RETIRADO");

    assertThat(matricular(tenant, docente, aula, estudiante).getResponse().getStatus())
        .isEqualTo(201);

    JsonNode miembros =
        json(call(get("/v1/aulas/{id}/miembros", aula).with(actor(tenant, docente, "DOC"))));
    assertThat(miembros).hasSize(1);
    assertThat(miembros.get(0).get("estado").asString()).isEqualTo("ACTIVO");
  }

  @Test
  void onlyTheTitularTeacherOrAnAdministratorCanWrite() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID docente = UUID.randomUUID();
    UUID otro = UUID.randomUUID();
    UUID administrador = UUID.randomUUID();
    UUID aula = nuevaAula(tenant, docente, "clave-rol", "ROL-1");

    assertThat(
            call(post("/v1/aulas/{id}/cierre", aula).with(actor(tenant, otro, "DOC")))
                .getResponse()
                .getStatus())
        .isEqualTo(403);
    assertThat(
            call(post("/v1/aulas/{id}/cierre", aula).with(actor(tenant, administrador, "ADM")))
                .getResponse()
                .getStatus())
        .isEqualTo(200);
    assertThat(
            call(post("/v1/aulas")
                    .with(actor(tenant, UUID.randomUUID(), "EST"))
                    .header("Idempotency-Key", "clave-estudiante")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(cuerpo(2026, UUID.randomUUID(), UUID.randomUUID(), null, "EST-1")))
                .getResponse()
                .getStatus())
        .isEqualTo(403);
  }

  @Test
  void anotherInstitutionCannotSeeTheClassroom() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID otro = UUID.randomUUID();
    UUID docente = UUID.randomUUID();
    UUID aula = nuevaAula(tenant, docente, "clave-rls", "RLS-1");

    assertThat(
            call(get("/v1/aulas/{id}", aula).with(actor(otro, docente, "DOC")))
                .getResponse()
                .getStatus())
        .isEqualTo(404);
    assertThat(json(call(get("/v1/aulas").with(actor(otro, docente, "DOC"))))).isEmpty();
  }

  @Test
  void theRelayPublishesEveryPendingEventAndDrainsTheOutbox() throws Exception {
    relay.publicarAhora();
    UUID tenant = UUID.randomUUID();
    UUID docente = UUID.randomUUID();
    UUID estudiante = UUID.randomUUID();
    UUID aula = nuevaAula(tenant, docente, "clave-outbox", "OUTBOX-1");
    matricular(tenant, docente, aula, estudiante);
    call(post("/v1/aulas/{id}/cierre", aula).with(actor(tenant, docente, "DOC")));

    assertThat(pendientes(tenant)).isEqualTo(3);
    assertThat(relay.publicarAhora()).isGreaterThanOrEqualTo(3);
    assertThat(pendientes(tenant)).isZero();
    verify(kafka, atLeast(3)).send(eq(TOPIC), anyString(), anyString());
  }

  private UUID nuevaAula(UUID tenant, UUID docente, String clave, String codigo) throws Exception {
    MvcResult creada = crear(tenant, docente, clave, UUID.randomUUID(), UUID.randomUUID(), codigo);
    assertThat(creada.getResponse().getStatus()).isEqualTo(201);
    return id(creada);
  }

  private MvcResult crear(
      UUID tenant, UUID docente, String clave, UUID paralelo, UUID asignatura, String codigo)
      throws Exception {
    return call(
        post("/v1/aulas")
            .with(actor(tenant, docente, "DOC"))
            .header("Idempotency-Key", clave)
            .contentType(MediaType.APPLICATION_JSON)
            .content(cuerpo(2026, paralelo, asignatura, null, codigo)));
  }

  private MvcResult matricular(UUID tenant, UUID docente, UUID aula, UUID estudiante)
      throws Exception {
    return call(
        post("/v1/aulas/{id}/miembros", aula)
            .with(actor(tenant, docente, "DOC"))
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                "{\"estudianteId\":\"%s\",\"nombreVisible\":\"Estudiante\"}"
                    .formatted(estudiante)));
  }

  private MvcResult call(MockHttpServletRequestBuilder request) throws Exception {
    return mvc.perform(request).andReturn();
  }

  private int pendientes(UUID tenant) {
    return jdbc.execute(
        (ConnectionCallback<Integer>) connection -> contarPendientes(connection, tenant));
  }

  private static int contarPendientes(Connection connection, UUID tenant) throws SQLException {
    connection.setAutoCommit(false);
    try {
      try (PreparedStatement tenantStatement =
          connection.prepareStatement("select set_config('app.tenant_id', ?, true)")) {
        tenantStatement.setString(1, tenant.toString());
        tenantStatement.execute();
      }
      try (PreparedStatement count =
          connection.prepareStatement(
              "select count(*) from aul.outbox where publicado_en is null")) {
        try (ResultSet result = count.executeQuery()) {
          result.next();
          return result.getInt(1);
        }
      }
    } finally {
      connection.rollback();
      connection.setAutoCommit(true);
    }
  }

  private static JwtRequestPostProcessor actor(UUID tenant, UUID actor, String... roles) {
    return jwt()
        .jwt(
            token ->
                token
                    .subject(actor.toString())
                    .claim("tid", tenant.toString())
                    .claim("roles", List.of(roles)));
  }

  private static String cuerpo(
      int anio, UUID paralelo, UUID asignatura, @Nullable UUID docente, String codigo) {
    String docenteJson = docente == null ? "" : "\"docenteId\":\"%s\",".formatted(docente);
    return """
        {
          "anioLectivo": %d,
          "paraleloId": "%s",
          "asignaturaId": "%s",
          %s
          "nombre": "Aula %s",
          "codigo": "%s"
        }
        """
        .formatted(anio, paralelo, asignatura, docenteJson, codigo, codigo);
  }

  private static UUID id(MvcResult result) throws Exception {
    return UUID.fromString(json(result).get("id").asString());
  }

  private static JsonNode json(MvcResult result) throws Exception {
    return JSON.readTree(result.getResponse().getContentAsString());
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

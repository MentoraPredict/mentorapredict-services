package ec.edu.mentora.classroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ec.edu.mentora.classroom.application.LoteActividadService;
import ec.edu.mentora.classroom.application.TopicosAul;
import ec.edu.mentora.classroom.application.port.out.CacheAulaPort;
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

/** End-to-end checks of units, announcements, calendar and hourly activity (MPC-422). */
@SuppressFBWarnings(
    value = "VA_FORMAT_STRING_USES_NEWLINE",
    justification = "The text block is a JSON request body, not a user-visible format string.")
@SpringBootTest(properties = "spring.kafka.listener.auto-startup=false")
@AutoConfigureMockMvc
@ContextConfiguration(initializers = AulContenidoIT.PostgresInitializer.class)
class AulContenidoIT {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private LoteActividadService lote;
  @Autowired private OutboxAulRelay relay;
  @MockitoBean private KafkaTemplate<String, String> kafka;
  @MockitoBean private CacheAulaPort cache;

  @BeforeEach
  void prepararBroker() {
    when(kafka.send(anyString(), anyString(), anyString()))
        .thenReturn(CompletableFuture.<SendResult<String, String>>completedFuture(null));
  }

  @Test
  void publishingAUnitIsIdempotentInvalidatesTheCacheAndRoutesToTheUnitTopic() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID docente = UUID.randomUUID();
    UUID aula = nuevaAula(tenant, docente, "clave-unidad", "UNIDAD-1");

    MvcResult primera = publicarUnidad(tenant, docente, aula, "unidad-1");
    assertThat(primera.getResponse().getStatus()).isEqualTo(201);
    UUID unidad = id(primera);

    MvcResult repetida = publicarUnidad(tenant, docente, aula, "unidad-1");
    assertThat(repetida.getResponse().getStatus()).isEqualTo(200);
    assertThat(id(repetida)).isEqualTo(unidad);

    JsonNode listado =
        json(call(get("/v1/aulas/{id}/unidades", aula).with(actor(tenant, docente, "DOC"))));
    assertThat(listado).hasSize(1);
    assertThat(listado.get(0).get("titulo").asString()).isEqualTo("Unidad 1");

    assertThat(topicoDe(tenant, "UnidadPublicada")).isEqualTo(TopicosAul.UNIDAD);
    verify(cache).invalidarAula(tenant, aula);

    relay.publicarAhora();
    verify(kafka, atLeastOnce()).send(eq(TopicosAul.UNIDAD), eq(unidad.toString()), anyString());
  }

  @Test
  void announcementsAreReadableOnlyByClassroomMembersAndRouteToTheirTopic() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID docente = UUID.randomUUID();
    UUID estudiante = UUID.randomUUID();
    UUID ajeno = UUID.randomUUID();
    UUID aula = nuevaAula(tenant, docente, "clave-anuncio", "ANUNCIO-1");
    assertThat(matricular(tenant, docente, aula, estudiante).getResponse().getStatus())
        .isEqualTo(201);

    MvcResult publicada = publicarAnuncio(tenant, docente, aula, "anuncio-1");
    assertThat(publicada.getResponse().getStatus()).isEqualTo(201);

    MvcResult miembro =
        call(get("/v1/aulas/{id}/anuncios", aula).with(actor(tenant, estudiante, "EST")));
    assertThat(miembro.getResponse().getStatus()).isEqualTo(200);
    JsonNode anuncios = json(miembro);
    assertThat(anuncios).hasSize(1);
    assertThat(anuncios.get(0).get("contenido").asString()).isEqualTo("Texto completo del aviso");

    assertThat(
            call(get("/v1/aulas/{id}/anuncios", aula).with(actor(tenant, ajeno, "EST")))
                .getResponse()
                .getStatus())
        .isEqualTo(403);

    assertThat(topicoDe(tenant, "AnuncioPublicado")).isEqualTo(TopicosAul.ANUNCIO);
    verify(cache).invalidarAula(tenant, aula);
  }

  @Test
  void activityIsAggregatedAndTheBatchPublishesOneEventPerClassroomAndHour() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID docente = UUID.randomUUID();
    UUID aula = nuevaAula(tenant, docente, "clave-actividad", "ACTIVIDAD-1");

    assertThat(
            registrarActividad(tenant, docente, aula, "{\"accesos\": 2, \"minutosActividad\": 10}")
                .getResponse()
                .getStatus())
        .isEqualTo(200);
    MvcResult segunda =
        registrarActividad(
            tenant,
            docente,
            aula,
            "{\"accesos\": 3, \"participaciones\": 1, \"minutosActividad\": 5}");
    assertThat(segunda.getResponse().getStatus()).isEqualTo(200);
    assertThat(json(segunda).get("accesos").asInt()).isEqualTo(5);
    assertThat(json(segunda).get("participaciones").asInt()).isEqualTo(1);

    JsonNode listado =
        json(
            call(
                get("/v1/aulas/{id}/actividad-del-aula", aula)
                    .with(actor(tenant, docente, "DOC"))));
    assertThat(listado).hasSize(1);
    assertThat(listado.get(0).get("accesos").asInt()).isEqualTo(5);

    cerrarHoraDeActividad(tenant, aula);
    assertThat(lote.publicarAhora()).isGreaterThanOrEqualTo(1);

    assertThat(eventosDe(tenant, "ActividadRegistrada")).isEqualTo(1);
    assertThat(topicoDe(tenant, "ActividadRegistrada")).isEqualTo(TopicosAul.ACTIVIDAD);
    String payload = payloadDe(tenant, "ActividadRegistrada");
    assertThat(payload)
        .doesNotContain(
            "\"estudianteId\"", "\"usuarioId\"", "\"personaId\"", "\"ip\"", "\"dispositivo\"");

    lote.publicarAhora();
    assertThat(eventosDe(tenant, "ActividadRegistrada")).isEqualTo(1);

    relay.publicarAhora();
    verify(kafka, atLeastOnce()).send(eq(TopicosAul.ACTIVIDAD), eq(aula.toString()), anyString());
  }

  private UUID nuevaAula(UUID tenant, UUID docente, String clave, String codigo) throws Exception {
    MvcResult creada = crear(tenant, docente, clave, codigo);
    assertThat(creada.getResponse().getStatus()).isEqualTo(201);
    return id(creada);
  }

  private MvcResult crear(UUID tenant, UUID docente, String clave, String codigo) throws Exception {
    return call(
        post("/v1/aulas")
            .with(actor(tenant, docente, "DOC"))
            .header("Idempotency-Key", clave)
            .contentType(MediaType.APPLICATION_JSON)
            .content(cuerpo(UUID.randomUUID(), UUID.randomUUID(), codigo)));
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

  private MvcResult publicarUnidad(UUID tenant, UUID docente, UUID aula, String clave)
      throws Exception {
    return call(
        post("/v1/aulas/{id}/unidades", aula)
            .with(actor(tenant, docente, "DOC"))
            .header("Idempotency-Key", clave)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"titulo\":\"Unidad 1\"}"));
  }

  private MvcResult publicarAnuncio(UUID tenant, UUID docente, UUID aula, String clave)
      throws Exception {
    return call(
        post("/v1/aulas/{id}/anuncios", aula)
            .with(actor(tenant, docente, "DOC"))
            .header("Idempotency-Key", clave)
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                "{\"titulo\":\"Aviso\",\"contenido\":\"Texto completo del aviso\",\"fijado\":true}"));
  }

  private MvcResult registrarActividad(UUID tenant, UUID docente, UUID aula, String cuerpo)
      throws Exception {
    return call(
        post("/v1/aulas/{id}/actividad-del-aula", aula)
            .with(actor(tenant, docente, "DOC"))
            .contentType(MediaType.APPLICATION_JSON)
            .content(cuerpo));
  }

  private MvcResult call(MockHttpServletRequestBuilder request) throws Exception {
    return mvc.perform(request).andReturn();
  }

  private String topicoDe(UUID tenant, String tipo) {
    return conTenant(
        tenant,
        connection -> {
          try (PreparedStatement statement =
              connection.prepareStatement(
                  "select topico from aul.outbox where evento_tipo = ? order by ocurrido_en desc limit 1")) {
            statement.setString(1, tipo);
            try (ResultSet result = statement.executeQuery()) {
              result.next();
              return result.getString(1);
            }
          }
        });
  }

  private int eventosDe(UUID tenant, String tipo) {
    return conTenant(
        tenant,
        connection -> {
          try (PreparedStatement statement =
              connection.prepareStatement(
                  "select count(*) from aul.outbox where evento_tipo = ?")) {
            statement.setString(1, tipo);
            try (ResultSet result = statement.executeQuery()) {
              result.next();
              return result.getInt(1);
            }
          }
        });
  }

  private String payloadDe(UUID tenant, String tipo) {
    return conTenant(
        tenant,
        connection -> {
          try (PreparedStatement statement =
              connection.prepareStatement(
                  "select payload::text from aul.outbox where evento_tipo = ? order by ocurrido_en desc limit 1")) {
            statement.setString(1, tipo);
            try (ResultSet result = statement.executeQuery()) {
              result.next();
              return result.getString(1);
            }
          }
        });
  }

  private void cerrarHoraDeActividad(UUID tenant, UUID aula) {
    conTenant(
        tenant,
        connection -> {
          try (PreparedStatement statement =
              connection.prepareStatement(
                  "update aul.actividad_hora"
                      + " set hora = date_trunc('hour', now()) - interval '1 hour'"
                      + " where aula_id = ?")) {
            statement.setObject(1, aula);
            return statement.executeUpdate();
          }
        });
  }

  private <T> T conTenant(UUID tenant, TenantWork<T> trabajo) {
    return jdbc.execute(
        (ConnectionCallback<T>)
            connection -> {
              connection.setAutoCommit(false);
              try {
                try (PreparedStatement statement =
                    connection.prepareStatement("select set_config('app.tenant_id', ?, true)")) {
                  statement.setString(1, tenant.toString());
                  statement.execute();
                }
                T resultado = trabajo.ejecutar(connection);
                connection.commit();
                return resultado;
              } catch (SQLException fallo) {
                connection.rollback();
                throw fallo;
              } finally {
                connection.setAutoCommit(true);
              }
            });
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

  private static String cuerpo(UUID paralelo, UUID asignatura, String codigo) {
    return """
        {
          "anioLectivo": 2026,
          "paraleloId": "%s",
          "asignaturaId": "%s",
          "nombre": "Aula %s",
          "codigo": "%s"
        }
        """
        .formatted(paralelo, asignatura, codigo, codigo);
  }

  private static UUID id(MvcResult result) throws Exception {
    return UUID.fromString(json(result).get("id").asString());
  }

  private static JsonNode json(MvcResult result) throws Exception {
    return JSON.readTree(result.getResponse().getContentAsString());
  }

  @FunctionalInterface
  private interface TenantWork<T> {
    T ejecutar(Connection connection) throws SQLException;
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

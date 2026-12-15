package ec.edu.mentora.aca.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.aca.infrastructure.outbox.RelayAcademico;
import ec.edu.mentora.aca.infrastructure.outbox.TenantsRelayAcademico;
import ec.edu.mentora.contracts.academic.v1.ActivatePeriodRequest;
import ec.edu.mentora.contracts.academic.v1.CreatePeriodRequest;
import ec.edu.mentora.contracts.academic.v1.IdRequest;
import ec.edu.mentora.contracts.academic.v1.PeriodState;
import io.grpc.Status;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.kafka.KafkaContainer;
import tools.jackson.databind.ObjectMapper;

@ResourceLock("aca-jwks-https-default-factory")
@SpringBootTest(
    properties = {
      "aca.events.relay-enabled=true",
      "aca.events.topic=aca-e2e-test-only",
      "aca.events.relay-delay-ms=3600000"
    })
@Import(ActivacionE2EIT.Config.class)
class ActivacionE2EIT extends BaseGrpcPostgresIT {
  private static final String TOPIC = "aca-e2e-test-only";
  private @Nullable JwksLocalPrueba jwks;
  private @Nullable UUID tenant;
  private String autorizado = "";
  private String denegado = "";
  @Autowired private RelayAcademico relay;
  @Autowired private InstitucionesPrueba instituciones;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private TransactionTemplate tx;
  @Autowired private KafkaAdmin admin;
  @Autowired private ObjectMapper json;

  @Override
  InterceptorAcademicoGrpc seguridad(UUID a, UUID b, Path temp) throws Exception {
    var generador = KeyPairGenerator.getInstance("RSA");
    generador.initialize(2048);
    var clave = generador.generateKeyPair();
    tenant = a;
    var local = JwksLocalPrueba.iniciar(temp.resolve("jwks"), (RSAPublicKey) clave.getPublic());
    jwks = local;
    var decoder =
        new ConfiguracionSeguridadAcademica()
            .decoderAcademico("https://issuer.example.test", local.url(), "aca-test");
    var seguridad =
        new SeguridadJwtAcademica(
            decoder,
            (metodo, sujeto, institucion, roles) ->
                institucion.equals(a)
                    && (metodo.endsWith("/CreatePeriod")
                        || metodo.endsWith("/GetPeriod")
                        || (metodo.endsWith("/ActivatePeriod") && roles.contains("AUTORIZADO"))));
    autorizado = JwtJwksPostgresIT.tokenConRol(clave, a, "AUTORIZADO");
    denegado = JwtJwksPostgresIT.tokenConRol(clave, a, "SIN_PERMISO");
    return new InterceptorAcademicoGrpc(seguridad);
  }

  @AfterEach
  void cerrarJwks() {
    if (jwks != null) {
      jwks.close();
    }
  }

  @Test
  void activacionAutorizadaLlegaAlBrokerConIdPersistido() {
    UUID institucion = java.util.Objects.requireNonNull(tenant);
    var usuario = cliente("Bearer " + autorizado);
    var periodo = usuario.createPeriod(periodo());
    var activo =
        usuario.activatePeriod(
            ActivatePeriodRequest.newBuilder()
                .setId(periodo.getId())
                .setExpectedVersion(0)
                .build());
    assertThat(activo.getState()).isEqualTo(PeriodState.PERIOD_STATE_ACTIVE);
    assertThat(activo.getVersion()).isEqualTo(1);
    var evento = outbox(institucion, UUID.fromString(periodo.getId()));
    assertThat(evento.get("tenant_id")).isEqualTo(institucion);
    assertThat(evento.get("aggregate_version")).isEqualTo(1L);
    assertThat(evento.get("published_at")).isNull();
    instituciones.configurar(institucion);
    relay.publicarPendientes();
    var confirmado = outbox(institucion, UUID.fromString(periodo.getId()));
    assertThat(confirmado.get("published_at")).isNotNull();
    var registro = leerEvento(institucion);
    assertThat(registro.key()).isEqualTo(institucion + ":PERIODO:" + periodo.getId());
    var envelope = json.readTree(registro.value());
    assertThat(envelope.get("id").asString())
        .isEqualTo(java.util.Objects.requireNonNull(evento.get("event_id")).toString());
    assertThat(envelope.get("tenantId").asString()).isEqualTo(institucion.toString());
    assertThat(envelope.get("aggregateVersion").asLong()).isEqualTo(1);
  }

  @Test
  void activacionSinPermisoNoCambiaEstadoNiPublica() {
    UUID institucion = java.util.Objects.requireNonNull(tenant);
    var permitido = cliente("Bearer " + autorizado);
    var periodo = permitido.createPeriod(periodo());
    try (var consumidor = consumidorAlFinal()) {
      instituciones.configurar(institucion);
      assertThatThrownBy(
              () ->
                  cliente("Bearer " + denegado)
                      .activatePeriod(
                          ActivatePeriodRequest.newBuilder()
                              .setId(periodo.getId())
                              .setExpectedVersion(0)
                              .build()))
          .satisfies(
              error ->
                  assertThat(Status.fromThrowable(error).getCode())
                      .isEqualTo(Status.Code.PERMISSION_DENIED));
      var actual = permitido.getPeriod(IdRequest.newBuilder().setId(periodo.getId()).build());
      assertThat(actual.getState()).isEqualTo(PeriodState.PERIOD_STATE_PLANNED);
      assertThat(actual.getVersion()).isZero();
      assertThat(contar(institucion, UUID.fromString(periodo.getId()))).isZero();
      relay.publicarPendientes();
      for (var registro : consumidor.poll(Duration.ofSeconds(2))) {
        assertThat(registro.key()).doesNotStartWith(institucion + ":");
      }
    }
  }

  private static CreatePeriodRequest periodo() {
    return CreatePeriodRequest.newBuilder()
        .setCode("E2E")
        .setName("Periodo")
        .setStartDate("2027-01-01")
        .setEndDate("2027-12-31")
        .build();
  }

  private Map<String, Object> outbox(UUID institucion, UUID id) {
    return java.util.Objects.requireNonNull(
        tx.execute(
            estado -> {
              jdbc.queryForObject(
                  "select set_config('app.tenant_id', ?, true)",
                  String.class,
                  institucion.toString());
              return jdbc.queryForMap(
                  "select tenant_id, event_id, aggregate_version, published_at from aca_outbox"
                      + " where tenant_id=? and aggregate_id=?",
                  institucion,
                  id);
            }));
  }

  private long contar(UUID institucion, UUID id) {
    return java.util.Objects.requireNonNull(
        tx.execute(
            estado -> {
              jdbc.queryForObject(
                  "select set_config('app.tenant_id', ?, true)",
                  String.class,
                  institucion.toString());
              return java.util.Objects.requireNonNull(
                  jdbc.queryForObject(
                      "select count(*) from aca_outbox where tenant_id=? and aggregate_id=?",
                      Long.class,
                      institucion,
                      id));
            }));
  }

  private KafkaConsumer<String, String> consumidorAlFinal() {
    var props = new HashMap<>(admin.getConfigurationProperties());
    props.put(ConsumerConfig.GROUP_ID_CONFIG, "aca-e2e-" + UUID.randomUUID());
    var consumer = new KafkaConsumer<>(props, new StringDeserializer(), new StringDeserializer());
    var particion = new TopicPartition(TOPIC, 0);
    consumer.assign(List.of(particion));
    consumer.seekToEnd(List.of(particion));
    assertThat(consumer.position(particion, Duration.ofSeconds(10))).isNotNegative();
    return consumer;
  }

  private ConsumerRecord<String, String> leerEvento(UUID institucion) {
    var props = new HashMap<>(admin.getConfigurationProperties());
    props.put(ConsumerConfig.GROUP_ID_CONFIG, "aca-e2e-" + UUID.randomUUID());
    props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
    try (var consumer =
        new KafkaConsumer<>(props, new StringDeserializer(), new StringDeserializer())) {
      consumer.subscribe(List.of(TOPIC));
      long limite = System.nanoTime() + Duration.ofSeconds(20).toNanos();
      while (System.nanoTime() < limite) {
        for (var registro : consumer.poll(Duration.ofMillis(500))) {
          if (registro.key().startsWith(institucion.toString() + ":")) {
            return registro;
          }
        }
      }
      throw new AssertionError("No event received");
    }
  }

  static final class InstitucionesPrueba implements TenantsRelayAcademico {
    private final AtomicReference<List<UUID>> lista = new AtomicReference<>(List.of());

    void configurar(UUID id) {
      lista.set(List.of(id));
    }

    @Override
    public List<UUID> tenants() {
      return lista.get();
    }
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class Config {
    @Bean
    @ServiceConnection
    KafkaContainer kafka() {
      return new KafkaContainer("apache/kafka:4.0.0");
    }

    @Bean
    InstitucionesPrueba instituciones() {
      return new InstitucionesPrueba();
    }

    @Bean
    NewTopic topicE2e() {
      return TopicBuilder.name(TOPIC).partitions(1).replicas(1).build();
    }
  }
}

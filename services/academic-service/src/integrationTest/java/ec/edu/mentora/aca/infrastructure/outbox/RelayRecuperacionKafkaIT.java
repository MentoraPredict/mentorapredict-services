package ec.edu.mentora.aca.infrastructure.outbox;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.aca.PostgresGrpcPrueba;
import ec.edu.mentora.aca.application.port.in.ActivarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.CerrarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.CrearPeriodoCommand;
import ec.edu.mentora.aca.application.port.in.CrearPeriodoUseCase;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(
    properties = {
      "aca.events.relay-enabled=true",
      "aca.events.topic=aca-relay-test-only",
      "aca.events.relay-delay-ms=3600000"
    })
@ContextConfiguration(initializers = PostgresGrpcPrueba.class)
@Import(RelayAcademicoKafkaIT.Config.class)
class RelayRecuperacionKafkaIT {
  @Autowired private CrearPeriodoUseCase crear;
  @Autowired private ActivarPeriodoUseCase activar;
  @Autowired private CerrarPeriodoUseCase cerrar;
  @Autowired private ReservasAcademicasJdbc reservas;
  @Autowired private RelayAcademico relay;
  @Autowired private RelayAcademicoKafkaIT.TenantPrueba tenants;
  @Autowired private KafkaTemplate<Object, Object> kafka;
  @Autowired private KafkaAdmin admin;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private TransactionTemplate tx;
  @Autowired private ObjectMapper json;

  @Test
  void falloDePublicacionYReintentoPosterior() {
    UUID tenant = UUID.randomUUID();
    UUID periodo = crearEvento(tenant, false);
    var propiedades = new HashMap<String, Object>();
    propiedades.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, "127.0.0.1:1");
    propiedades.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
    propiedades.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
    propiedades.put(ProducerConfig.MAX_BLOCK_MS_CONFIG, 1000);
    var fabrica = new DefaultKafkaProducerFactory<Object, Object>(propiedades);
    try {
      var defectuoso =
          new RelayAcademico(
              reservas,
              new KafkaTemplate<>(fabrica),
              () -> List.of(tenant),
              new ConfiguracionRelayAcademico.Salida(json, "aca-relay-test-only"));
      defectuoso.publicarPendientes();
      assertThat(intentos(tenant)).isEqualTo(1);
    } finally {
      fabrica.destroy();
    }
    habilitarReintento(tenant);
    tenants.configurar(tenant);
    relay.publicarPendientes();
    assertThat(leer(tenant, 1)).hasSize(1);
    assertThat(publicados(tenant)).isEqualTo(1);
    assertThat(periodo).isNotNull();
  }

  @Test
  void ackSinMarcadoYEnvioObsoletoProducenDuplicadosConIdEstable() throws Exception {
    UUID tenant = UUID.randomUUID();
    UUID periodo = crearEvento(tenant, true);
    TenantContext.set(tenant);
    try {
      var viejo = reservas.reservar(UUID.randomUUID(), 120).orElseThrow();
      enviarManual(viejo);
      vencer(tenant, viejo.id());
      var nuevo = reservas.reservar(UUID.randomUUID(), 120).orElseThrow();
      assertThat(nuevo.id()).isEqualTo(viejo.id());
      enviarManual(nuevo);
      assertThat(reservas.confirmar(nuevo.id(), nuevo.reserva())).isTrue();
      var posterior = reservas.reservar(UUID.randomUUID(), 120).orElseThrow();
      assertThat(posterior.tipo()).isEqualTo("PeriodoCerrado");
      enviarManual(posterior);
      assertThat(reservas.confirmar(posterior.id(), posterior.reserva())).isTrue();
      enviarManual(viejo);
      assertThat(reservas.confirmar(viejo.id(), viejo.reserva())).isFalse();
      var mensajes = leer(tenant, 4);
      assertThat(mensajes)
          .allSatisfy(r -> assertThat(r.key()).isEqualTo(tenant + ":PERIODO:" + periodo));
      assertThat(id(mensajes.get(0))).isEqualTo(viejo.id().toString());
      assertThat(id(mensajes.get(1))).isEqualTo(viejo.id().toString());
      assertThat(id(mensajes.get(2))).isEqualTo(posterior.id().toString());
      assertThat(id(mensajes.get(3))).isEqualTo(viejo.id().toString());
    } finally {
      TenantContext.clear();
    }
  }

  @Test
  void workersConcurrentesNoReservanElMismoAgregadoAlMismoTiempo() throws Exception {
    UUID tenant = UUID.randomUUID();
    crearEvento(tenant, true);
    var inicio = new CountDownLatch(1);
    var ejecutor = Executors.newFixedThreadPool(2);
    try {
      var a = ejecutor.submit(() -> reservarConcurrente(tenant, inicio));
      var b = ejecutor.submit(() -> reservarConcurrente(tenant, inicio));
      inicio.countDown();
      var primera = a.get(10, TimeUnit.SECONDS);
      var segunda = b.get(10, TimeUnit.SECONDS);
      assertThat((primera.isPresent() ? 1 : 0) + (segunda.isPresent() ? 1 : 0)).isEqualTo(1);
      var elegido = primera.or(() -> segunda).orElseThrow();
      enviarManual(elegido);
      TenantContext.set(tenant);
      try {
        assertThat(reservas.confirmar(elegido.id(), elegido.reserva())).isTrue();
      } finally {
        TenantContext.clear();
      }
      assertThat(leer(tenant, 1)).hasSize(1);
    } finally {
      ejecutor.shutdownNow();
      assertThat(ejecutor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
    }
  }

  private Optional<EventoReservado> reservarConcurrente(UUID tenant, CountDownLatch inicio)
      throws InterruptedException {
    if (!inicio.await(10, TimeUnit.SECONDS)) {
      throw new IllegalStateException("timeout");
    }
    TenantContext.set(tenant);
    try {
      return reservas.reservar(UUID.randomUUID(), 120);
    } finally {
      TenantContext.clear();
    }
  }

  private UUID crearEvento(UUID tenant, boolean conCierre) {
    TenantContext.set(tenant);
    try {
      var periodo =
          crear.crear(
              new CrearPeriodoCommand(
                  "P", "Periodo", LocalDate.parse("2027-01-01"), LocalDate.parse("2027-12-31")));
      var activo = activar.activar(periodo.id(), 0);
      if (conCierre) {
        cerrar.ejecutar(periodo.id(), activo.version());
      }
      return periodo.id();
    } finally {
      TenantContext.clear();
    }
  }

  private void enviarManual(EventoReservado evento) throws Exception {
    String clave = evento.tenant() + ":" + evento.agregadoTipo() + ":" + evento.agregado();
    String carga =
        json.writeValueAsString(Map.of("id", evento.id().toString(), "type", evento.tipo()));
    kafka.send("aca-relay-test-only", clave, carga).get(10, TimeUnit.SECONDS);
  }

  private String id(ConsumerRecord<String, String> registro) {
    return json.readTree(registro.value()).get("id").asString();
  }

  private void vencer(UUID tenant, UUID evento) {
    cambiarTiempo(
        tenant,
        "update aca_outbox set reserved_until = clock_timestamp() - interval '1 second' where"
            + " event_id = ?",
        evento);
  }

  private void habilitarReintento(UUID tenant) {
    cambiarTiempo(
        tenant,
        "update aca_outbox set retry_after = clock_timestamp() - interval '1 second' where"
            + " tenant_id = ?",
        tenant);
  }

  private void cambiarTiempo(UUID tenant, String sql, UUID valor) {
    tx.executeWithoutResult(
        estado -> {
          jdbc.queryForObject(
              "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
          jdbc.update(sql, valor);
        });
  }

  private int intentos(UUID tenant) {
    return valor(tenant, "select coalesce(sum(attempts),0) from aca_outbox");
  }

  private int publicados(UUID tenant) {
    return valor(tenant, "select count(*) from aca_outbox where published_at is not null");
  }

  private int valor(UUID tenant, String consulta) {
    return java.util.Objects.requireNonNull(
        tx.execute(
            estado -> {
              jdbc.queryForObject(
                  "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
              return java.util.Objects.requireNonNull(jdbc.queryForObject(consulta, Integer.class));
            }));
  }

  private List<ConsumerRecord<String, String>> leer(UUID tenant, int cantidad) {
    var props = new HashMap<>(admin.getConfigurationProperties());
    props.put(ConsumerConfig.GROUP_ID_CONFIG, "aca-recuperacion-" + UUID.randomUUID());
    props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
    try (var consumidor =
        new KafkaConsumer<>(props, new StringDeserializer(), new StringDeserializer())) {
      var encontrados = new ArrayList<ConsumerRecord<String, String>>();
      consumidor.subscribe(List.of("aca-relay-test-only"));
      long limite = System.nanoTime() + Duration.ofSeconds(20).toNanos();
      while (System.nanoTime() < limite) {
        for (var registro : consumidor.poll(Duration.ofMillis(500))) {
          if (registro.key().startsWith(tenant.toString() + ":")) {
            encontrados.add(registro);
          }
        }
        if (encontrados.size() >= cantidad) {
          return List.copyOf(encontrados);
        }
      }
      throw new AssertionError("Missing expected test messages");
    }
  }
}

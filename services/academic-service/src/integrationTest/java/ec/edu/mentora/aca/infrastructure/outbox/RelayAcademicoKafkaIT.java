package ec.edu.mentora.aca.infrastructure.outbox;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.aca.PostgresGrpcPrueba;
import ec.edu.mentora.aca.application.port.in.ActivarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.CrearPeriodoCommand;
import ec.edu.mentora.aca.application.port.in.CrearPeriodoUseCase;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.Duration;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.test.context.ContextConfiguration;
import org.testcontainers.kafka.KafkaContainer;

@SpringBootTest(
    properties = {
      "aca.events.relay-enabled=true",
      "aca.events.topic=aca-relay-test-only",
      "aca.events.relay-delay-ms=3600000"
    })
@ContextConfiguration(initializers = PostgresGrpcPrueba.class)
@Import(RelayAcademicoKafkaIT.Config.class)
class RelayAcademicoKafkaIT {
  @Autowired private CrearPeriodoUseCase crear;
  @Autowired private ActivarPeriodoUseCase activar;
  @Autowired private RelayAcademico relay;
  @Autowired private TenantPrueba tenants;
  @Autowired private KafkaAdmin admin;

  @Test
  void publicaEventoConfirmadoConClaveYIdEstable() {
    UUID tenant = UUID.randomUUID();
    TenantContext.set(tenant);
    UUID periodo;
    try {
      periodo =
          crear
              .crear(
                  new CrearPeriodoCommand(
                      "P", "Periodo", LocalDate.parse("2027-01-01"), LocalDate.parse("2027-12-31")))
              .id();
      activar.activar(periodo, 0);
    } finally {
      TenantContext.clear();
    }
    tenants.lista.set(List.of(tenant));
    relay.publicarPendientes();
    var registro = leer(tenant);
    assertThat(registro.key()).isEqualTo(tenant + ":PERIODO:" + periodo);
    assertThat(registro.value())
        .contains("PeriodoActivado", tenant.toString(), periodo.toString(), "\"id\"");
  }

  private org.apache.kafka.clients.consumer.ConsumerRecord<String, String> leer(UUID tenant) {
    var props = new HashMap<>(admin.getConfigurationProperties());
    props.put(ConsumerConfig.GROUP_ID_CONFIG, "aca-test-" + UUID.randomUUID());
    props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
    try (var consumer =
        new KafkaConsumer<>(props, new StringDeserializer(), new StringDeserializer())) {
      consumer.subscribe(List.of("aca-relay-test-only"));
      long limite = System.nanoTime() + Duration.ofSeconds(20).toNanos();
      while (System.nanoTime() < limite) {
        for (var registro : consumer.poll(Duration.ofMillis(500))) {
          if (registro.key().startsWith(tenant.toString() + ":")) {
            return registro;
          }
        }
      }
      throw new AssertionError("No candidate event received");
    }
  }

  static final class TenantPrueba implements TenantsRelayAcademico {
    private final AtomicReference<List<UUID>> lista = new AtomicReference<>(List.of());

    @Override
    public List<UUID> tenants() {
      return lista.get();
    }

    void configurar(UUID tenant) {
      lista.set(List.of(tenant));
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
    TenantPrueba tenantPrueba() {
      return new TenantPrueba();
    }
  }
}

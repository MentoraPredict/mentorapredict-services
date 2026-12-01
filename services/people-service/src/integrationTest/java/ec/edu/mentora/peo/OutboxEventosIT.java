package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.peo.application.port.in.RegistrarPersonaUseCase;
import ec.edu.mentora.peo.infrastructure.outbox.OutboxEventoPeoAdapter;
import ec.edu.mentora.peo.infrastructure.outbox.RelayKafkaPeo;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.Duration;
import java.util.HashMap;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.transaction.support.TransactionTemplate;

@PruebaDeIntegracion
@Import(ContenedoresEventosConfig.class)
class OutboxEventosIT {
  @Autowired private JdbcTemplate jdbc;
  @Autowired private TransactionTemplate transaccion;
  @Autowired private RegistrarPersonaUseCase personas;
  @Autowired private RelayKafkaPeo relay;
  @Autowired private OutboxEventoPeoAdapter outbox;
  @Autowired private KafkaAdmin kafkaAdmin;
  private final UUID tenant = UUID.randomUUID();

  @AfterEach
  void limpiarTenant() {
    TenantContext.clear();
  }

  @Test
  void negocioYOutboxSeReviertenEnLaMismaTransaccion() {
    TenantContext.set(tenant);
    try {
      transaccion.executeWithoutResult(
          status -> {
            personas.crear(new byte[] {1, 2, 3});
            throw new IllegalStateException("rollback de prueba");
          });
    } catch (IllegalStateException expected) {
      assertThat(expected).hasMessage("rollback de prueba");
    }
    assertThat(cantidadTenant("persona")).isZero();
    assertThat(outbox.pendientes(100)).isEmpty();
  }

  @Test
  void relayPublicaEnvelopeSinDatosPersonales() {
    TenantContext.set(tenant);
    personas.crear(new byte[] {9, 8, 7});
    relay.publicarPendientes();
    TenantContext.clear();

    var properties = new HashMap<>(kafkaAdmin.getConfigurationProperties());
    properties.put(ConsumerConfig.GROUP_ID_CONFIG, "peo-contract-test-" + UUID.randomUUID());
    properties.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
    try (KafkaConsumer<String, String> consumer =
        new KafkaConsumer<>(properties, new StringDeserializer(), new StringDeserializer())) {
      consumer.subscribe(java.util.List.of("mp.b.persona.v1"));
      var record =
          consumer.poll(Duration.ofSeconds(10)).records("mp.b.persona.v1").iterator().next();
      assertThat(record.key()).isEqualTo(tenant.toString());
      assertThat(record.value())
          .contains("EVT-PEO-PersonaRegistrada", "tenantId", tenant.toString());
      assertThat(record.value()).doesNotContain("datosCifrados");
    }
  }

  private int cantidadTenant(String tabla) {
    return java.util.Objects.requireNonNull(
        transaccion.execute(
            status -> {
              jdbc.queryForObject(
                  "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
              return java.util.Objects.requireNonNull(
                  jdbc.queryForObject("select count(*) from " + tabla, Integer.class));
            }));
  }
}

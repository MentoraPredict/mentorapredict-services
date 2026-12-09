package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.peo.application.port.in.RegistrarPersonaUseCase;
import ec.edu.mentora.peo.infrastructure.outbox.RelayKafkaPeo;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.test.context.TestPropertySource;

@PruebaDeIntegracion
@Import(ContenedoresEventosConfig.class)
@TestPropertySource(properties = "peo.events.relay-enabled=true")
class PublicacionOutboxIT {
  @Autowired private RegistrarPersonaUseCase personas;
  @Autowired private RelayKafkaPeo relay;
  @Autowired private KafkaAdmin kafkaAdmin;
  private final UUID tenant = UUID.randomUUID();

  @AfterEach
  void limpiarTenant() {
    TenantContext.clear();
  }

  @Test
  void relayPublicaEnvelopeSinDatosPersonales() {
    TenantContext.set(tenant);
    personas.crear(new byte[] {9, 8, 7});
    relay.publicarPendientes();
    TenantContext.clear();

    var record = EventosKafkaPrueba.leer(kafkaAdmin, tenant);
    assertThat(record.key()).isEqualTo(tenant.toString());
    assertThat(record.value()).contains("EVT-PEO-PersonaRegistrada", "tenantId", tenant.toString());
    assertThat(record.value()).doesNotContain("datosCifrados");
  }
}

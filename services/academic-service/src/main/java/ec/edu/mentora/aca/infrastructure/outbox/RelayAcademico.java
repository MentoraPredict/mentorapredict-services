package ec.edu.mentora.aca.infrastructure.outbox;

import ec.edu.mentora.platform.tenant.TenantScope;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.ObjectMapper;

/** At-least-once relay; Kafka publication occurs after the reservation transaction commits. */
@Component
@ConditionalOnProperty(name = "aca.events.relay-enabled", havingValue = "true")
public final class RelayAcademico {
  private static final Logger LOG = LoggerFactory.getLogger(RelayAcademico.class);
  private final ReservasAcademicasJdbc reservas;
  private final KafkaTemplate<Object, Object> kafka;
  private final TenantsRelayAcademico tenants;
  private final ObjectMapper json;
  private final String topic;

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification = "Spring manages the relay collaborators.")
  public RelayAcademico(
      ReservasAcademicasJdbc reservas,
      KafkaTemplate<Object, Object> kafka,
      TenantsRelayAcademico tenants,
      ConfiguracionRelayAcademico.Salida salida) {
    this.reservas = reservas;
    this.kafka = kafka;
    this.tenants = tenants;
    this.json = salida.json();
    this.topic = salida.topic();
  }

  @Scheduled(fixedDelayString = "${aca.events.relay-delay-ms:1000}")
  public void publicarPendientes() {
    if (TransactionSynchronizationManager.isActualTransactionActive()) {
      throw new IllegalStateException("Relay cannot publish inside a transaction");
    }
    for (UUID tenant : tenants.tenants()) {
      try {
        TenantScope.enTenant(tenant, () -> publicarUno());
      } catch (RuntimeException error) {
        LOG.warn("ACA relay failed for a tenant");
      }
    }
  }

  private boolean publicarUno() {
    var pendiente = reservas.reservar(UUID.randomUUID(), 120);
    if (pendiente.isEmpty()) {
      return false;
    }
    EventoReservado evento = pendiente.orElseThrow();
    try {
      String clave = evento.tenant() + ":" + evento.agregadoTipo() + ":" + evento.agregado();
      kafka.send(topic, clave, serializar(evento)).get(10, TimeUnit.SECONDS);
      if (!reservas.confirmar(evento.id(), evento.reserva())) {
        LOG.warn("ACA relay reservation expired before confirmation");
      }
    } catch (InterruptedException error) {
      reservas.fallar(evento.id(), evento.reserva(), 30);
      Thread.currentThread().interrupt();
    } catch (ExecutionException | TimeoutException | RuntimeException error) {
      reservas.fallar(evento.id(), evento.reserva(), 30);
      LOG.warn("ACA relay will retry an event");
    }
    return true;
  }

  private String serializar(EventoReservado evento) {
    Map<String, Object> envelope = new LinkedHashMap<>();
    envelope.put("id", evento.id().toString());
    envelope.put("tenantId", evento.tenant().toString());
    envelope.put("type", evento.tipo());
    envelope.put("aggregateType", evento.agregadoTipo());
    envelope.put("aggregateId", evento.agregado().toString());
    envelope.put("aggregateVersion", evento.version());
    envelope.put("schemaVersion", evento.schemaVersion());
    envelope.put("time", evento.instante().toString());
    evento.correlacion().ifPresent(valor -> envelope.put("correlationId", valor));
    envelope.put("data", json.readTree(evento.payload()));
    return json.writeValueAsString(envelope);
  }
}

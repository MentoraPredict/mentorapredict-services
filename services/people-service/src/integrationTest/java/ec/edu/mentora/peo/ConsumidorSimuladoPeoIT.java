package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.peo.application.evento.EventoPeo;
import ec.edu.mentora.peo.application.evento.PublicadorEventosPeo;
import ec.edu.mentora.peo.domain.VinculoEstudianteRepresentante;
import ec.edu.mentora.peo.infrastructure.outbox.RelayKafkaPeo;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

@PruebaDeIntegracion
@Import(ContenedoresEventosConfig.class)
@TestPropertySource(
    properties = {"peo.events.relay-enabled=true", "spring.datasource.hikari.maximum-pool-size=4"})
class ConsumidorSimuladoPeoIT {
  @Autowired private PublicadorEventosPeo publicador;
  @Autowired private RelayKafkaPeo relay;
  @Autowired private KafkaAdmin kafka;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private TransactionTemplate transaccion;
  @Autowired private ObjectMapper json;
  @Autowired private Flyway flyway;
  private final UUID tenant = UUID.randomUUID();
  private ConsumidorSimuladoPeo consumidor;
  private List<ConsumerRecord<String, String>> mensajes;

  @BeforeEach
  void preparar() {
    JdbcTemplate admin =
        new JdbcTemplate(Objects.requireNonNull(flyway.getConfiguration().getDataSource()));
    admin.execute(
        "create table if not exists peo_test_inbox "
            + "(tenant_id uuid not null, event_id uuid not null, primary key (tenant_id, event_id))");
    admin.execute(
        "create table if not exists peo_test_efecto "
            + "(tenant_id uuid not null, event_id uuid not null, tipo text not null, "
            + "primary key (tenant_id, event_id))");
    admin.execute("grant select, insert on peo_test_inbox, peo_test_efecto to peo_app");
    consumidor = nuevoConsumidor();
    UUID persona = UUID.randomUUID();
    UUID representante = UUID.randomUUID();
    TenantContext.set(tenant);
    transaccion.executeWithoutResult(
        estado -> {
          publicador.personaRegistrada(persona, "ACTIVA");
          publicador.datosPersonalesActualizados(persona, "ACTIVA");
          publicador.perfilEstudianteRegistrado(persona, "ACTIVO");
          publicador.perfilDocenteRegistrado(persona, "ACTIVO");
          publicador.perfilRepresentanteRegistrado(persona, "ACTIVO");
          publicador.vinculoFamiliarRegistrado(
              new VinculoEstudianteRepresentante(
                  persona, representante, VinculoEstudianteRepresentante.TipoVinculo.MADRE, true));
        });
    relay.publicarPendientes();
    mensajes = EventosKafkaPrueba.leer(kafka, tenant, 6);
  }

  @AfterEach
  void limpiar() {
    TenantContext.clear();
  }

  @Test
  void consumeLosSeisTiposPublicadosYConfirmaEfectos() {
    assertThat(mensajes)
        .allSatisfy(
            mensaje -> {
              assertThat(mensaje.key()).isEqualTo(tenant.toString());
              assertThat(consumidor.procesar(mensaje.value(), false)).isTrue();
            });
    assertThat(mensajes.stream().map(mensaje -> consumidor.deserializar(mensaje.value()).tipo()))
        .containsExactlyInAnyOrder(
            "EVT-PEO-PersonaRegistrada",
            "EVT-PEO-DatosPersonalesActualizados",
            "EVT-PEO-PerfilEstudianteRegistrado",
            "EVT-PEO-PerfilDocenteRegistrado",
            "EVT-PEO-PerfilRepresentanteRegistrado",
            "EVT-PEO-VinculoFamiliarRegistrado");
    assertThat(consumidor.contar("inbox", tenant)).isEqualTo(6);
    assertThat(consumidor.contar("efecto", tenant)).isEqualTo(6);
  }

  @Test
  void deduplicaTrasReiniciarYSeparaElAmbitoInstitucional() {
    String mensaje = mensajes.getFirst().value();
    assertThat(consumidor.procesar(mensaje, false)).isTrue();
    assertThat(nuevoConsumidor().procesar(mensaje, false)).isFalse();
    EventoPeo original = consumidor.deserializar(mensaje);
    UUID otroTenant = UUID.randomUUID();
    EventoPeo mismoIdEnOtroTenant =
        new EventoPeo(
            original.id(),
            otroTenant,
            original.correlationId(),
            original.tipo(),
            original.agregadoId(),
            original.schemaVersion(),
            original.occurredAt(),
            original.data());
    assertThat(nuevoConsumidor().procesar(json.writeValueAsString(mismoIdEnOtroTenant), false))
        .isTrue();
    assertThat(consumidor.contar("efecto", tenant)).isEqualTo(1);
    assertThat(consumidor.contar("efecto", otroTenant)).isEqualTo(1);
  }

  @Test
  void falloRevierteInboxYEfectoYPermiteReintento() {
    String mensaje = mensajes.getFirst().value();
    assertThatThrownBy(() -> consumidor.procesar(mensaje, true))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("fallo simulado");
    assertThat(consumidor.contar("inbox", tenant)).isZero();
    assertThat(consumidor.contar("efecto", tenant)).isZero();
    assertThat(nuevoConsumidor().procesar(mensaje, false)).isTrue();
    assertThat(consumidor.contar("inbox", tenant)).isEqualTo(1);
    assertThat(consumidor.contar("efecto", tenant)).isEqualTo(1);
  }

  @Test
  void recepcionesConcurrentesSoloAplicanUnEfecto() throws Exception {
    String mensaje = mensajes.getFirst().value();
    CountDownLatch inicio = new CountDownLatch(1);
    try (var ejecutor = Executors.newFixedThreadPool(2)) {
      var primero =
          ejecutor.submit(
              () -> {
                inicio.await();
                return nuevoConsumidor().procesar(mensaje, false);
              });
      var segundo =
          ejecutor.submit(
              () -> {
                inicio.await();
                return nuevoConsumidor().procesar(mensaje, false);
              });
      inicio.countDown();
      assertThat(List.of(primero.get(15, TimeUnit.SECONDS), segundo.get(15, TimeUnit.SECONDS)))
          .containsExactlyInAnyOrder(true, false);
    }
    assertThat(consumidor.contar("inbox", tenant)).isEqualTo(1);
    assertThat(consumidor.contar("efecto", tenant)).isEqualTo(1);
  }

  @Test
  void aceptaEventosDistintosFueraDeOrdenSinInferirRevision() {
    String primero = mensajes.get(0).value();
    String segundo = mensajes.get(1).value();
    assertThat(consumidor.deserializar(primero).id())
        .isNotEqualTo(consumidor.deserializar(segundo).id());
    assertThat(consumidor.procesar(segundo, false)).isTrue();
    assertThat(consumidor.procesar(primero, false)).isTrue();
    assertThat(consumidor.contar("efecto", tenant)).isEqualTo(2);
    // schemaVersion is a schema identifier; no per-entity revision orders these events.
  }

  private ConsumidorSimuladoPeo nuevoConsumidor() {
    return new ConsumidorSimuladoPeo(jdbc, transaccion, json);
  }
}

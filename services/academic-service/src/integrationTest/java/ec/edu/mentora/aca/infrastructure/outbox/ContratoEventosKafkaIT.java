package ec.edu.mentora.aca.infrastructure.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.aca.PostgresGrpcPrueba;
import ec.edu.mentora.aca.application.port.in.ActivarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.ActualizarCupoCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarCupoUseCase;
import ec.edu.mentora.aca.application.port.in.CerrarGrupoUseCase;
import ec.edu.mentora.aca.application.port.in.CerrarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.CrearCursoCommand;
import ec.edu.mentora.aca.application.port.in.CrearCursoUseCase;
import ec.edu.mentora.aca.application.port.in.CrearGrupoCommand;
import ec.edu.mentora.aca.application.port.in.CrearGrupoUseCase;
import ec.edu.mentora.aca.application.port.in.CrearNivelCommand;
import ec.edu.mentora.aca.application.port.in.CrearNivelUseCase;
import ec.edu.mentora.aca.application.port.in.CrearPeriodoCommand;
import ec.edu.mentora.aca.application.port.in.CrearPeriodoUseCase;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import org.apache.avro.Protocol;
import org.apache.avro.Schema;
import org.apache.avro.generic.GenericData;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.test.context.ContextConfiguration;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(
    properties = {
      "aca.events.relay-enabled=true",
      "aca.events.topic=aca-relay-test-only",
      "aca.events.relay-delay-ms=3600000"
    })
@ContextConfiguration(initializers = PostgresGrpcPrueba.class)
@Import(RelayAcademicoKafkaIT.Config.class)
class ContratoEventosKafkaIT {
  @Autowired private CrearPeriodoUseCase crearPeriodo;
  @Autowired private ActivarPeriodoUseCase activar;
  @Autowired private CerrarPeriodoUseCase cerrarPeriodo;
  @Autowired private CrearNivelUseCase crearNivel;
  @Autowired private CrearCursoUseCase crearCurso;
  @Autowired private CrearGrupoUseCase crearGrupo;
  @Autowired private ActualizarCupoUseCase capacidad;
  @Autowired private CerrarGrupoUseCase cerrarGrupo;
  @Autowired private RelayAcademico relay;
  @Autowired private RelayAcademicoKafkaIT.TenantPrueba tenants;
  @Autowired private KafkaAdmin admin;
  @Autowired private ObjectMapper json;

  @Test
  void rechazaCamposAusentesYTiposIncorrectos() throws Exception {
    Protocol protocolo =
        Protocol.parse(Path.of("docs/contracts/aca-eventos-candidatos-v1.avpr").toFile());
    Schema schema = java.util.Objects.requireNonNull(protocolo.getType("CapacidadActualizada"));
    assertThatThrownBy(() -> convertir(json.readTree("{\"capacidad\":20}"), schema))
        .isInstanceOf(AssertionError.class);
    assertThatThrownBy(
            () -> convertir(json.readTree("{\"capacidad\":\"20\",\"ocupados\":0}"), schema))
        .isInstanceOf(AssertionError.class);
  }

  @Test
  void cuatroEventosRealesCumplenElModeloAvroCandidato() throws Exception {
    UUID tenant = UUID.randomUUID();
    producirCambios(tenant);
    tenants.configurar(tenant);
    for (int i = 0; i < 4; i++) {
      relay.publicarPendientes();
    }
    Protocol protocolo =
        Protocol.parse(Path.of("docs/contracts/aca-eventos-candidatos-v1.avpr").toFile());
    List<String> tipos = new ArrayList<>();
    for (String mensaje : leer(tenant)) {
      JsonNode root = json.readTree(mensaje);
      validarEnvelope(root, protocolo, tenant);
      tipos.add(campo(root, "type").asString());
    }
    assertThat(tipos)
        .containsExactlyInAnyOrder(
            "PeriodoActivado", "PeriodoCerrado", "ParaleloCreado", "CapacidadActualizada");
  }

  private void producirCambios(UUID tenant) {
    TenantContext.set(tenant);
    try {
      var periodo =
          crearPeriodo.crear(
              new CrearPeriodoCommand(
                  "P", "Periodo", LocalDate.parse("2027-01-01"), LocalDate.parse("2027-12-31")));
      var activo = activar.activar(periodo.id(), 0);
      var nivel = crearNivel.crear(new CrearNivelCommand("N", "Nivel", 1));
      var curso = crearCurso.crear(new CrearCursoCommand(nivel.id(), "C", "Curso", 1));
      var grupo = crearGrupo.crear(new CrearGrupoCommand(periodo.id(), curso.id(), "A", 20));
      var actualizado = capacidad.actualizar(new ActualizarCupoCommand(grupo.id(), 25, 0));
      cerrarGrupo.ejecutar(grupo.id(), actualizado.version());
      cerrarPeriodo.ejecutar(periodo.id(), activo.version());
    } finally {
      TenantContext.clear();
    }
  }

  private void validarEnvelope(JsonNode root, Protocol protocolo, UUID tenant) {
    String tipo = campo(root, "type").asString();
    Schema payloadSchema = java.util.Objects.requireNonNull(protocolo.getType(tipo));
    GenericData.Record payload = convertir(campo(root, "data"), payloadSchema);
    Schema schema = java.util.Objects.requireNonNull(protocolo.getType("EventoAcademico"));
    GenericData.Record envelope = convertirEnvelope(root, schema, payload);
    assertThat(GenericData.get().validate(schema, envelope)).isTrue();
    assertThat(UUID.fromString(campo(root, "id").asString()).toString())
        .isEqualTo(campo(root, "id").asString());
    assertThat(UUID.fromString(campo(root, "tenantId").asString())).isEqualTo(tenant);
    assertThat(UUID.fromString(campo(root, "aggregateId").asString()).toString())
        .isEqualTo(campo(root, "aggregateId").asString());
    assertThat(Instant.parse(campo(root, "time").asString())).isNotNull();
    assertThat(campo(root, "aggregateVersion").asLong()).isNotNegative();
    assertThat(campo(root, "schemaVersion").asInt()).isEqualTo(1);
    if (tipo.equals("ParaleloCreado")) {
      UUID.fromString(campo(campo(root, "data"), "periodoId").asString());
      UUID.fromString(campo(campo(root, "data"), "cursoId").asString());
    }
  }

  private static GenericData.Record convertirEnvelope(
      JsonNode root, Schema schema, GenericData.Record payload) {
    var record = new GenericData.Record(schema);
    for (Schema.Field field : schema.getFields()) {
      String nombre = field.name();
      if (nombre.equals("data")) {
        record.put(nombre, payload);
      } else if (nombre.equals("correlationId")) {
        JsonNode valor = root.get(nombre);
        record.put(nombre, valor == null || valor.isNull() ? null : valor.asString());
      } else {
        record.put(nombre, escalar(root, field));
      }
    }
    return record;
  }

  private static GenericData.Record convertir(JsonNode nodo, Schema schema) {
    var record = new GenericData.Record(schema);
    assertThat(nodo.size()).isEqualTo(schema.getFields().size());
    for (Schema.Field field : schema.getFields()) {
      record.put(field.name(), escalar(nodo, field));
    }
    assertThat(GenericData.get().validate(schema, record)).isTrue();
    return record;
  }

  private static Object escalar(JsonNode nodo, Schema.Field field) {
    JsonNode valor = campo(nodo, field.name());
    return switch (field.schema().getType()) {
      case STRING -> {
        assertThat(valor.isString()).isTrue();
        yield valor.asString();
      }
      case LONG -> {
        assertThat(valor.isIntegralNumber()).isTrue();
        yield valor.asLong();
      }
      case INT -> {
        assertThat(valor.isInt()).isTrue();
        yield valor.asInt();
      }
      default -> throw new IllegalArgumentException("Unexpected candidate field type");
    };
  }

  private static JsonNode campo(JsonNode nodo, String nombre) {
    return java.util.Objects.requireNonNull(nodo.get(nombre), nombre);
  }

  private List<String> leer(UUID tenant) {
    var props = new HashMap<>(admin.getConfigurationProperties());
    props.put(ConsumerConfig.GROUP_ID_CONFIG, "aca-schema-" + UUID.randomUUID());
    props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
    try (var consumidor =
        new KafkaConsumer<>(props, new StringDeserializer(), new StringDeserializer())) {
      var encontrados = new ArrayList<String>();
      consumidor.subscribe(List.of("aca-relay-test-only"));
      long limite = System.nanoTime() + Duration.ofSeconds(20).toNanos();
      while (System.nanoTime() < limite) {
        for (var registro : consumidor.poll(Duration.ofMillis(500))) {
          if (registro.key().startsWith(tenant + ":")) {
            encontrados.add(registro.value());
          }
        }
        if (encontrados.size() >= 4) {
          return List.copyOf(encontrados);
        }
      }
      throw new AssertionError("Four candidate events not received");
    }
  }
}

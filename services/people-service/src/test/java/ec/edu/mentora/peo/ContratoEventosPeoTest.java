package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import ec.edu.mentora.peo.application.evento.EventoPeo;
import ec.edu.mentora.peo.application.evento.EventosPeo;
import ec.edu.mentora.peo.application.evento.ValidacionEventoPeo;
import ec.edu.mentora.peo.domain.VinculoEstudianteRepresentante;
import ec.edu.mentora.peo.infrastructure.outbox.OutboxEventoPeoAdapter;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;

class ContratoEventosPeoTest {
  @AfterEach
  void limpiarTenant() {
    TenantContext.clear();
  }

  @Test
  void seisEventosUsanLosCamposDelIdlYEnvelopeLocalEnJson() {
    UUID tenant = UUID.randomUUID();
    UUID persona = UUID.randomUUID();
    UUID representante = UUID.randomUUID();
    UUID eventId = UUID.randomUUID();
    Instant instante = Instant.parse("2026-01-01T00:00:00Z");
    TenantContext.set(tenant);
    EventosPeo eventos = new EventosPeo(() -> eventId, Clock.fixed(instante, ZoneOffset.UTC));
    List<EventoPeo> creados = crearEventos(eventos, persona, representante);
    assertThat(creados.stream().map(EventoPeo::tipo))
        .containsExactly(
            "EVT-PEO-PersonaRegistrada",
            "EVT-PEO-DatosPersonalesActualizados",
            "EVT-PEO-PerfilEstudianteRegistrado",
            "EVT-PEO-PerfilDocenteRegistrado",
            "EVT-PEO-PerfilRepresentanteRegistrado",
            "EVT-PEO-VinculoFamiliarRegistrado");
    EnvelopeEsperado esperado = new EnvelopeEsperado(eventId, tenant, persona, instante);
    for (EventoPeo evento : creados) {
      verificarEnvelope(evento, esperado);
    }
    assertThat(creados.subList(0, 5))
        .allSatisfy(
            evento ->
                assertThat(evento.data().keySet())
                    .containsExactlyInAnyOrder("personaId", "estado"));
    assertThat(creados.get(5).data())
        .containsOnlyKeys("estudianteId", "representanteId", "tipo", "principal")
        .containsEntry("principal", true);
  }

  private List<EventoPeo> crearEventos(EventosPeo eventos, UUID persona, UUID representante) {
    return List.of(
        eventos.personaRegistrada(persona, "ACTIVA"),
        eventos.datosPersonalesActualizados(persona, "ACTIVA"),
        eventos.perfilEstudianteRegistrado(persona, "ACTIVO"),
        eventos.perfilDocenteRegistrado(persona, "ACTIVO"),
        eventos.perfilRepresentanteRegistrado(persona, "ACTIVO"),
        eventos.vinculoFamiliarRegistrado(
            new VinculoEstudianteRepresentante(
                persona, representante, VinculoEstudianteRepresentante.TipoVinculo.MADRE, true)));
  }

  private void verificarEnvelope(EventoPeo evento, EnvelopeEsperado esperado) {
    ValidacionEventoPeo.validar(evento);
    assertThat(evento.id()).isEqualTo(esperado.eventId());
    assertThat(evento.tenantId()).isEqualTo(esperado.tenant());
    assertThat(evento.correlationId()).isNotBlank();
    assertThat(evento.agregadoId()).isEqualTo(esperado.persona().toString());
    assertThat(evento.schemaVersion()).isEqualTo(1);
    assertThat(evento.occurredAt()).isEqualTo(esperado.instante());
    String serializado = JsonMapper.builder().build().writeValueAsString(evento);
    assertThat(serializado)
        .contains(
            "\"id\"",
            "\"tenantId\"",
            "\"correlationId\"",
            "\"tipo\"",
            "\"agregadoId\"",
            "\"schemaVersion\":1",
            "\"occurredAt\"",
            "\"data\"")
        .doesNotContain("datosCifrados", "nombre", "documento", "fechaNacimiento");
  }

  @Test
  void rechazaVersionTiposCamposFaltantesYDatosAdicionales() {
    List<EventoPeo> invalidos = eventosInvalidos();
    for (EventoPeo evento : invalidos) {
      assertThatThrownBy(() -> ValidacionEventoPeo.validar(evento))
          .isInstanceOf(IllegalArgumentException.class);
    }
    JdbcTemplate jdbc = mock(JdbcTemplate.class);
    var outbox = new OutboxEventoPeoAdapter(jdbc, JsonMapper.builder().build());
    assertThatThrownBy(() -> outbox.registrar(invalidos.get(3)))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(jdbc);
  }

  private List<EventoPeo> eventosInvalidos() {
    UUID id = UUID.randomUUID();
    Instant ahora = Instant.parse("2026-01-01T00:00:00Z");
    String tipo = "EVT-PEO-PersonaRegistrada";
    return List.of(
        new EventoPeo(
            id, id, "c", tipo, "a", 2, ahora, Map.of("personaId", "p", "estado", "ACTIVA")),
        new EventoPeo(id, id, "c", tipo, "a", 1, ahora, Map.of("personaId", "p")),
        new EventoPeo(id, id, "c", tipo, "a", 1, ahora, Map.of("personaId", 1, "estado", "ACTIVA")),
        new EventoPeo(
            id,
            id,
            "c",
            tipo,
            "a",
            1,
            ahora,
            Map.of("personaId", "p", "estado", "ACTIVA", "nombre", "dato")),
        new EventoPeo(
            id,
            id,
            "c",
            "EVT-PEO-VinculoFamiliarRegistrado",
            "a",
            1,
            ahora,
            Map.of(
                "estudianteId",
                "e",
                "representanteId",
                "r",
                "tipo",
                "MADRE",
                "principal",
                "true")));
  }

  @Test
  void consumidorSimuladoIgnoraDuplicadosPorIdentificadorEstable() {
    UUID eventoId = UUID.randomUUID();
    Set<UUID> procesados = new HashSet<>();
    int[] aplicaciones = {0};

    procesar(eventoId, procesados, aplicaciones);
    procesar(eventoId, procesados, aplicaciones);

    assertThat(aplicaciones[0]).isEqualTo(1);
  }

  private void procesar(UUID eventoId, Set<UUID> procesados, int[] aplicaciones) {
    if (procesados.add(eventoId)) {
      aplicaciones[0]++;
    }
  }

  private record EnvelopeEsperado(UUID eventId, UUID tenant, UUID persona, Instant instante) {}
}

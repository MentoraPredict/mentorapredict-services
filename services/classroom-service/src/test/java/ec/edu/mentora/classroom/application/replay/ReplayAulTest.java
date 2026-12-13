package ec.edu.mentora.classroom.application.replay;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.classroom.application.evento.ConsumidorPersona;
import ec.edu.mentora.classroom.application.evento.TopicoAul;
import ec.edu.mentora.classroom.application.proyeccion.MensajeReplay;
import ec.edu.mentora.classroom.application.proyeccion.PersonaProyectada;
import ec.edu.mentora.classroom.application.proyeccion.ProyectarPersona;
import ec.edu.mentora.classroom.application.proyeccion.ProyectarVinculo;
import ec.edu.mentora.classroom.infrastructure.kafka.AnalizadorJson;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ReplayAulTest {

  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final int TOTAL = 100;

  private final Map<UUID, PersonaProyectada> personas = new HashMap<>();
  private final Set<String> inbox = new HashSet<>();

  @Test
  void replayingOneHundredEventsAppliesEachOneOnce() {
    ReplayAul replay = replay();
    long ultimo = TOTAL - 1L;

    ResultadoReplay primera = replay.reproducir(TopicoAul.PERSONA, 0, 0, ultimo);
    ResultadoReplay segunda = replay.reproducir(TopicoAul.PERSONA, 0, 0, ultimo);

    assertThat(primera.leidos()).isEqualTo(TOTAL);
    assertThat(primera.aplicados()).isEqualTo(TOTAL);
    assertThat(segunda.leidos()).isEqualTo(TOTAL);
    assertThat(segunda.aplicados()).isZero();
    assertThat(personas).hasSize(TOTAL);
    assertThat(inbox).hasSize(TOTAL);
  }

  private ReplayAul replay() {
    ProyectarPersona proyeccion =
        new ProyectarPersona(
            (cabecera, consumidor) ->
                inbox.add(cabecera.tenantId() + "|" + consumidor.clave() + "|" + cabecera.id()),
            persona -> personas.put(persona.personaId(), persona));
    ProyectarVinculo vinculos = new ProyectarVinculo((cabecera, consumidor) -> true, vinculo -> {});
    ConsumidorPersona consumidor =
        new ConsumidorPersona(
            new AnalizadorJson(JsonMapper.builder().build()), proyeccion, vinculos);
    List<MensajeReplay> lote = lote(TOTAL);
    return new ReplayAul((topico, particion, desde, hasta) -> lote, List.of(consumidor));
  }

  private static List<MensajeReplay> lote(int cantidad) {
    List<MensajeReplay> mensajes = new ArrayList<>(cantidad);
    for (int i = 0; i < cantidad; i++) {
      UUID persona = UUID.nameUUIDFromBytes(("persona-" + i).getBytes(StandardCharsets.UTF_8));
      UUID evento = UUID.nameUUIDFromBytes(("evento-" + i).getBytes(StandardCharsets.UTF_8));
      mensajes.add(
          new MensajeReplay(
              i,
              "{\"id\":\""
                  + evento
                  + "\",\"type\":\"EVT-PEO-PersonaActualizada\",\"tenantId\":\""
                  + TENANT
                  + "\",\"correlationId\":\"corr-"
                  + i
                  + "\",\"time\":\"2026-09-01T12:00:00Z\",\"data\":{\"personaId\":\""
                  + persona
                  + "\",\"nombreVisible\":\"Persona "
                  + i
                  + "\",\"version\":"
                  + (i + 1)
                  + "}}"));
    }
    return mensajes;
  }
}

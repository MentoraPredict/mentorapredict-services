package ec.edu.mentora.classroom.application.replay;

import ec.edu.mentora.classroom.application.evento.TopicoAul;
import ec.edu.mentora.classroom.application.port.in.ConsumidorTopico;
import ec.edu.mentora.classroom.application.port.out.FuenteReplay;
import ec.edu.mentora.classroom.application.proyeccion.MensajeReplay;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Replays an offset range through the normal consumers.
 *
 * <p>The inbox of each consumer makes the replay idempotent: the first pass applies the messages
 * and a second pass applies none, leaving the same state.
 */
@Service
public class ReplayAul {

  private final FuenteReplay fuente;
  private final Map<TopicoAul, ConsumidorTopico> consumidores;

  public ReplayAul(FuenteReplay fuente, List<ConsumidorTopico> consumidores) {
    this.fuente = fuente;
    this.consumidores = new EnumMap<>(TopicoAul.class);
    for (ConsumidorTopico consumidor : consumidores) {
      this.consumidores.put(consumidor.topico(), consumidor);
    }
  }

  /** Applies the range and reports how many messages were read and how many were new. */
  public ResultadoReplay reproducir(TopicoAul topico, int particion, long desde, long hasta) {
    if (particion < 0 || desde < 0 || hasta < desde) {
      throw new IllegalArgumentException("Invalid replay range");
    }
    ConsumidorTopico consumidor = consumidores.get(topico);
    if (consumidor == null) {
      throw new IllegalArgumentException("No consumer for topic " + topico);
    }
    List<MensajeReplay> mensajes = fuente.listar(topico, particion, desde, hasta);
    int aplicados = 0;
    for (MensajeReplay mensaje : mensajes) {
      if (consumidor.consumir(mensaje.valor())) {
        aplicados++;
      }
    }
    return new ResultadoReplay(topico, particion, desde, hasta, mensajes.size(), aplicados);
  }
}

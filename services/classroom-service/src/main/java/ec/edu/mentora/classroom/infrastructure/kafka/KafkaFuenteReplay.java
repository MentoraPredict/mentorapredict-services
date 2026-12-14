package ec.edu.mentora.classroom.infrastructure.kafka;

import ec.edu.mentora.classroom.application.evento.TopicoAul;
import ec.edu.mentora.classroom.application.port.out.FuenteReplay;
import ec.edu.mentora.classroom.application.proyeccion.MensajeReplay;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Reads a range of one partition with a private consumer, so a replay never touches the live
 * consumer group offsets.
 */
@Component
public class KafkaFuenteReplay implements FuenteReplay {

  private final OpcionesKafka opciones;
  private final PropiedadesEventos propiedades;

  public KafkaFuenteReplay(OpcionesKafka opciones, PropiedadesEventos propiedades) {
    this.opciones = opciones;
    this.propiedades = propiedades;
  }

  @Override
  public List<MensajeReplay> listar(TopicoAul topico, int particion, long desde, long hasta) {
    return new LectorRango(opciones.paraReplay())
        .leer(propiedades.topico(topico), particion, desde, hasta);
  }
}

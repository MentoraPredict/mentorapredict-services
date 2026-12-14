package ec.edu.mentora.classroom.application.port.out;

import ec.edu.mentora.classroom.application.evento.TopicoAul;
import ec.edu.mentora.classroom.application.proyeccion.MensajeReplay;
import java.util.List;

/** Reads an offset range of a topic without joining the live consumer group. */
public interface FuenteReplay {

  /** Messages between both offsets, inclusive, of one partition. */
  List<MensajeReplay> listar(TopicoAul topico, int particion, long desde, long hasta);
}

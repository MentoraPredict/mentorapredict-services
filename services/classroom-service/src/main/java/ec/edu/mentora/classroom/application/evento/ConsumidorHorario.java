package ec.edu.mentora.classroom.application.evento;

import ec.edu.mentora.classroom.application.port.in.ConsumidorTopico;
import ec.edu.mentora.classroom.application.port.out.AnalizadorEventos;
import ec.edu.mentora.classroom.application.proyeccion.ProyectarHorario;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Consumer of the schedule topic. */
@Component
public class ConsumidorHorario implements ConsumidorTopico {

  private final AnalizadorEventos analizador;
  private final ProyectarHorario horarios;

  public ConsumidorHorario(AnalizadorEventos analizador, ProyectarHorario horarios) {
    this.analizador = analizador;
    this.horarios = horarios;
  }

  @Override
  public TopicoAul topico() {
    return TopicoAul.HORARIO;
  }

  @Override
  @Transactional
  public boolean consumir(String mensaje) {
    EventoCabecera cabecera = analizador.cabecera(mensaje);
    return ContextoEvento.ejecutar(
        cabecera,
        () -> {
          if (TipoEvento.desde(cabecera.tipo()) != TipoEvento.HORARIO_PUBLICADO) {
            throw new IllegalArgumentException(
                "Event " + cabecera.tipo() + " does not belong to the schedule topic");
          }
          return horarios.aplicar(cabecera, analizador.datos(mensaje, HorarioPublicado.class));
        });
  }
}

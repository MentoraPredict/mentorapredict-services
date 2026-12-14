package ec.edu.mentora.classroom.application.evento;

import ec.edu.mentora.classroom.application.port.in.ConsumidorTopico;
import ec.edu.mentora.classroom.application.port.out.AnalizadorEventos;
import ec.edu.mentora.classroom.application.proyeccion.ProyectarPeriodo;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Consumer of the academic-period topic. */
@Component
public class ConsumidorPeriodo implements ConsumidorTopico {

  private final AnalizadorEventos analizador;
  private final ProyectarPeriodo periodos;

  public ConsumidorPeriodo(AnalizadorEventos analizador, ProyectarPeriodo periodos) {
    this.analizador = analizador;
    this.periodos = periodos;
  }

  @Override
  public TopicoAul topico() {
    return TopicoAul.PERIODO;
  }

  @Override
  @Transactional
  public boolean consumir(String mensaje) {
    EventoCabecera cabecera = analizador.cabecera(mensaje);
    return ContextoEvento.ejecutar(
        cabecera,
        () ->
            switch (TipoEvento.desde(cabecera.tipo())) {
              case PERIODO_ABIERTO ->
                  periodos.abierto(cabecera, analizador.datos(mensaje, PeriodoAbierto.class));
              case PERIODO_CERRADO ->
                  periodos.cerrado(cabecera, analizador.datos(mensaje, PeriodoCerrado.class));
              default -> throw inesperado(cabecera);
            });
  }

  private static IllegalArgumentException inesperado(EventoCabecera cabecera) {
    return new IllegalArgumentException(
        "Event " + cabecera.tipo() + " does not belong to the period topic");
  }
}

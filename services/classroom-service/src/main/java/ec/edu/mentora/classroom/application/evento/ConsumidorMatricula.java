package ec.edu.mentora.classroom.application.evento;

import ec.edu.mentora.classroom.application.port.in.ConsumidorTopico;
import ec.edu.mentora.classroom.application.port.out.AnalizadorEventos;
import ec.edu.mentora.classroom.application.proyeccion.ProyectarMatricula;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Consumer of the enrollment topic: confirmation, cancellation and transfer. */
@Component
public class ConsumidorMatricula implements ConsumidorTopico {

  private final AnalizadorEventos analizador;
  private final ProyectarMatricula matriculas;

  public ConsumidorMatricula(AnalizadorEventos analizador, ProyectarMatricula matriculas) {
    this.analizador = analizador;
    this.matriculas = matriculas;
  }

  @Override
  public TopicoAul topico() {
    return TopicoAul.MATRICULA;
  }

  @Override
  @Transactional
  public boolean consumir(String mensaje) {
    EventoCabecera cabecera = analizador.cabecera(mensaje);
    return ContextoEvento.ejecutar(
        cabecera,
        () ->
            switch (TipoEvento.desde(cabecera.tipo())) {
              case MATRICULA_CONFIRMADA ->
                  matriculas.confirmada(
                      cabecera, analizador.datos(mensaje, MatriculaConfirmada.class));
              case MATRICULA_ANULADA ->
                  matriculas.anulada(cabecera, analizador.datos(mensaje, MatriculaAnulada.class));
              case TRASLADO_COMPLETADO ->
                  matriculas.traslado(
                      cabecera, analizador.datos(mensaje, TrasladoCompletado.class));
              default -> throw inesperado(cabecera);
            });
  }

  private static IllegalArgumentException inesperado(EventoCabecera cabecera) {
    return new IllegalArgumentException(
        "Event " + cabecera.tipo() + " does not belong to the enrollment topic");
  }
}

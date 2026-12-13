package ec.edu.mentora.classroom.application.evento;

import ec.edu.mentora.classroom.application.port.in.ConsumidorTopico;
import ec.edu.mentora.classroom.application.port.out.AnalizadorEventos;
import ec.edu.mentora.classroom.application.proyeccion.ProyectarParalelo;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Consumer of the section topic. */
@Component
public class ConsumidorParalelo implements ConsumidorTopico {

  private final AnalizadorEventos analizador;
  private final ProyectarParalelo paralelos;

  public ConsumidorParalelo(AnalizadorEventos analizador, ProyectarParalelo paralelos) {
    this.analizador = analizador;
    this.paralelos = paralelos;
  }

  @Override
  public TopicoAul topico() {
    return TopicoAul.PARALELO;
  }

  @Override
  @Transactional
  public boolean consumir(String mensaje) {
    EventoCabecera cabecera = analizador.cabecera(mensaje);
    return ContextoEvento.ejecutar(
        cabecera,
        () -> {
          if (TipoEvento.desde(cabecera.tipo()) != TipoEvento.PARALELO_CREADO) {
            throw new IllegalArgumentException(
                "Event " + cabecera.tipo() + " does not belong to the section topic");
          }
          return paralelos.aplicar(cabecera, analizador.datos(mensaje, ParaleloCreado.class));
        });
  }
}

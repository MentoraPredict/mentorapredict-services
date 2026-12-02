package ec.edu.mentora.classroom.application.evento;

import ec.edu.mentora.classroom.application.port.in.ConsumidorTopico;
import ec.edu.mentora.classroom.application.port.out.AnalizadorEventos;
import ec.edu.mentora.classroom.application.proyeccion.ProyectarDistributivo;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Consumer of the teaching-distribution topic. */
@Component
public class ConsumidorDistributivo implements ConsumidorTopico {

  private final AnalizadorEventos analizador;
  private final ProyectarDistributivo distributivos;

  public ConsumidorDistributivo(AnalizadorEventos analizador, ProyectarDistributivo distributivos) {
    this.analizador = analizador;
    this.distributivos = distributivos;
  }

  @Override
  public TopicoAul topico() {
    return TopicoAul.DISTRIBUTIVO;
  }

  @Override
  @Transactional
  public boolean consumir(String mensaje) {
    EventoCabecera cabecera = analizador.cabecera(mensaje);
    return ContextoEvento.ejecutar(
        cabecera,
        () -> {
          if (TipoEvento.desde(cabecera.tipo()) != TipoEvento.DISTRIBUTIVO_PUBLICADO) {
            throw new IllegalArgumentException(
                "Event " + cabecera.tipo() + " does not belong to the distribution topic");
          }
          return distributivos.aplicar(
              cabecera, analizador.datos(mensaje, DistributivoPublicado.class));
        });
  }
}

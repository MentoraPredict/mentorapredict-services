package ec.edu.mentora.attendance.application.evento;

import ec.edu.mentora.attendance.application.port.in.ConsumidorTopico;
import ec.edu.mentora.attendance.application.port.out.AnalizadorEventos;
import ec.edu.mentora.attendance.application.proyeccion.ProyectarVinculo;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Consumer of the person topic: representative links only. */
@Component
public class ConsumidorPersona implements ConsumidorTopico {

  private final AnalizadorEventos analizador;
  private final ProyectarVinculo vinculos;

  public ConsumidorPersona(AnalizadorEventos analizador, ProyectarVinculo vinculos) {
    this.analizador = analizador;
    this.vinculos = vinculos;
  }

  @Override
  public TopicoAtt topico() {
    return TopicoAtt.PERSONA;
  }

  @Override
  @Transactional
  public boolean consumir(String mensaje) {
    EventoCabecera cabecera = analizador.cabecera(mensaje);
    return ContextoEvento.ejecutar(
        cabecera,
        () ->
            switch (TipoEvento.desde(cabecera.tipo())) {
              case VINCULO_REPRESENTANTE_CREADO ->
                  vinculos.crear(
                      cabecera, analizador.datos(mensaje, VinculoRepresentanteCreado.class));
              case VINCULO_REPRESENTANTE_REVOCADO ->
                  vinculos.revocar(
                      cabecera, analizador.datos(mensaje, VinculoRepresentanteRevocado.class));
              default -> throw inesperado(cabecera);
            });
  }

  private static IllegalArgumentException inesperado(EventoCabecera cabecera) {
    return new IllegalArgumentException(
        "Event " + cabecera.tipo() + " does not belong to the person topic");
  }
}

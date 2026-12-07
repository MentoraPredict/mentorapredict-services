package ec.edu.mentora.classroom.application.evento;

import ec.edu.mentora.classroom.application.port.in.ConsumidorTopico;
import ec.edu.mentora.classroom.application.port.out.AnalizadorEventos;
import ec.edu.mentora.classroom.application.proyeccion.ProyectarPersona;
import ec.edu.mentora.classroom.application.proyeccion.ProyectarVinculo;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Consumer of the person topic: person updates and representative links. */
@Component
public class ConsumidorPersona implements ConsumidorTopico {

  private final AnalizadorEventos analizador;
  private final ProyectarPersona personas;
  private final ProyectarVinculo vinculos;

  public ConsumidorPersona(
      AnalizadorEventos analizador, ProyectarPersona personas, ProyectarVinculo vinculos) {
    this.analizador = analizador;
    this.personas = personas;
    this.vinculos = vinculos;
  }

  @Override
  public TopicoAul topico() {
    return TopicoAul.PERSONA;
  }

  @Override
  @Transactional
  public boolean consumir(String mensaje) {
    EventoCabecera cabecera = analizador.cabecera(mensaje);
    return ContextoEvento.ejecutar(
        cabecera,
        () ->
            switch (TipoEvento.desde(cabecera.tipo())) {
              case PERSONA_ACTUALIZADA ->
                  personas.aplicar(cabecera, analizador.datos(mensaje, PersonaActualizada.class));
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

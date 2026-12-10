package ec.edu.mentora.attendance.application.evento;

import ec.edu.mentora.attendance.application.port.in.ConsumidorTopico;
import ec.edu.mentora.attendance.application.port.out.AnalizadorEventos;
import ec.edu.mentora.attendance.application.proyeccion.ProyectarAula;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Consumer of the classroom topic: creation, enrollment, withdrawal and closure. */
@Component
public class ConsumidorAula implements ConsumidorTopico {

  private final AnalizadorEventos analizador;
  private final ProyectarAula aulas;

  public ConsumidorAula(AnalizadorEventos analizador, ProyectarAula aulas) {
    this.analizador = analizador;
    this.aulas = aulas;
  }

  @Override
  public TopicoAtt topico() {
    return TopicoAtt.AULA;
  }

  @Override
  @Transactional
  public boolean consumir(String mensaje) {
    EventoCabecera cabecera = analizador.cabecera(mensaje);
    return ContextoEvento.ejecutar(
        cabecera,
        () ->
            switch (TipoEvento.desde(cabecera.tipo())) {
              case AULA_CREADA ->
                  aulas.crear(cabecera, analizador.datos(mensaje, AulaCreada.class));
              case ESTUDIANTE_MATRICULADO ->
                  aulas.matricular(
                      cabecera, analizador.datos(mensaje, EstudianteMatriculado.class));
              case ESTUDIANTE_RETIRADO ->
                  aulas.retirar(cabecera, analizador.datos(mensaje, EstudianteRetirado.class));
              case AULA_CERRADA ->
                  aulas.cerrar(cabecera, analizador.datos(mensaje, AulaCerrada.class));
              default -> throw inesperado(cabecera);
            });
  }

  private static IllegalArgumentException inesperado(EventoCabecera cabecera) {
    return new IllegalArgumentException(
        "Event " + cabecera.tipo() + " does not belong to the classroom topic");
  }
}

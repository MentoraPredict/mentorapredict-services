package ec.edu.mentora.classroom.application.proyeccion;

import ec.edu.mentora.classroom.application.evento.ConsumidorAul;
import ec.edu.mentora.classroom.application.evento.EstadoPeriodo;
import ec.edu.mentora.classroom.application.evento.EventoCabecera;
import ec.edu.mentora.classroom.application.evento.PeriodoAbierto;
import ec.edu.mentora.classroom.application.evento.PeriodoCerrado;
import ec.edu.mentora.classroom.application.port.out.AulaProyeccion;
import ec.edu.mentora.classroom.application.port.out.PeriodoProyeccion;
import ec.edu.mentora.classroom.application.port.out.RegistroEventos;
import ec.edu.mentora.classroom.domain.EstadoAula;
import org.springframework.stereotype.Component;

/** Projects the academic period and opens or closes the classrooms of its school year. */
@Component
public class ProyectarPeriodo {

  private final RegistroEventos registro;
  private final PeriodoProyeccion periodos;
  private final AulaProyeccion aulas;
  private final BitacoraProyeccion bitacora;

  public ProyectarPeriodo(
      RegistroEventos registro,
      PeriodoProyeccion periodos,
      AulaProyeccion aulas,
      BitacoraProyeccion bitacora) {
    this.registro = registro;
    this.periodos = periodos;
    this.aulas = aulas;
    this.bitacora = bitacora;
  }

  public boolean abierto(EventoCabecera cabecera, PeriodoAbierto evento) {
    if (!primeraVez(cabecera)) {
      return false;
    }
    periodos.guardar(
        new PeriodoProyectado(
            evento.periodoId(),
            evento.anioId(),
            evento.anioLectivo(),
            evento.tipo(),
            evento.iniciaEn(),
            evento.terminaEn(),
            EstadoPeriodo.ABIERTO,
            cabecera.ocurridoEn()));
    aulas.cambiarEstadoPorAnio(evento.anioLectivo(), EstadoAula.ACTIVA);
    bitacora.proyectado(cabecera, "periodo=ABIERTO periodoId=" + evento.periodoId());
    return true;
  }

  public boolean cerrado(EventoCabecera cabecera, PeriodoCerrado evento) {
    if (!primeraVez(cabecera)) {
      return false;
    }
    periodos.guardar(
        new PeriodoProyectado(
            evento.periodoId(),
            evento.anioId(),
            evento.anioLectivo(),
            null,
            null,
            null,
            EstadoPeriodo.CERRADO,
            cabecera.ocurridoEn()));
    aulas.cambiarEstadoPorAnio(evento.anioLectivo(), EstadoAula.ARCHIVADA);
    bitacora.proyectado(cabecera, "periodo=CERRADO periodoId=" + evento.periodoId());
    return true;
  }

  private boolean primeraVez(EventoCabecera cabecera) {
    if (registro.registrar(cabecera, ConsumidorAul.PERIODO)) {
      return true;
    }
    bitacora.duplicado("Periodo", cabecera);
    return false;
  }
}

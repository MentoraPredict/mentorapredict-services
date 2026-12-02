package ec.edu.mentora.classroom.application.proyeccion;

import ec.edu.mentora.classroom.application.evento.CambioMatricula;
import ec.edu.mentora.classroom.application.evento.ConsumidorAul;
import ec.edu.mentora.classroom.application.evento.EstadoMatricula;
import ec.edu.mentora.classroom.application.evento.EventoCabecera;
import ec.edu.mentora.classroom.application.evento.MatriculaAnulada;
import ec.edu.mentora.classroom.application.evento.MatriculaConfirmada;
import ec.edu.mentora.classroom.application.evento.TrasladoCompletado;
import ec.edu.mentora.classroom.application.port.out.RegistroEventos;
import org.springframework.stereotype.Component;

/** Projects the three enrollment events into the classroom membership. */
@Component
public class ProyectarMatricula {

  private final RegistroEventos registro;
  private final SincronizadorMatricula sincronizador;
  private final BitacoraProyeccion bitacora;

  public ProyectarMatricula(
      RegistroEventos registro, SincronizadorMatricula sincronizador, BitacoraProyeccion bitacora) {
    this.registro = registro;
    this.sincronizador = sincronizador;
    this.bitacora = bitacora;
  }

  public boolean confirmada(EventoCabecera cabecera, MatriculaConfirmada evento) {
    if (!primeraVez(cabecera)) {
      return false;
    }
    sincronizador.aplicar(
        new CambioMatricula(
            evento.estudianteId(),
            evento.paraleloId(),
            EstadoMatricula.CONFIRMADA,
            evento.nombreVisible(),
            cabecera.ocurridoEn()));
    bitacora.proyectado(cabecera, "matricula=CONFIRMADA estudianteId=" + evento.estudianteId());
    return true;
  }

  public boolean anulada(EventoCabecera cabecera, MatriculaAnulada evento) {
    if (!primeraVez(cabecera)) {
      return false;
    }
    sincronizador.aplicar(
        new CambioMatricula(
            evento.estudianteId(),
            evento.paraleloId(),
            EstadoMatricula.ANULADA,
            null,
            cabecera.ocurridoEn()));
    bitacora.proyectado(cabecera, "matricula=ANULADA estudianteId=" + evento.estudianteId());
    return true;
  }

  public boolean traslado(EventoCabecera cabecera, TrasladoCompletado evento) {
    if (!primeraVez(cabecera)) {
      return false;
    }
    sincronizador.aplicar(
        new CambioMatricula(
            evento.estudianteId(),
            evento.paraleloAnteriorId(),
            EstadoMatricula.ANULADA,
            null,
            cabecera.ocurridoEn()));
    sincronizador.aplicar(
        new CambioMatricula(
            evento.estudianteId(),
            evento.paraleloNuevoId(),
            EstadoMatricula.CONFIRMADA,
            evento.nombreVisible(),
            cabecera.ocurridoEn()));
    bitacora.proyectado(cabecera, "traslado estudianteId=" + evento.estudianteId());
    return true;
  }

  private boolean primeraVez(EventoCabecera cabecera) {
    if (registro.registrar(cabecera, ConsumidorAul.MATRICULA)) {
      return true;
    }
    bitacora.duplicado("Matricula", cabecera);
    return false;
  }
}

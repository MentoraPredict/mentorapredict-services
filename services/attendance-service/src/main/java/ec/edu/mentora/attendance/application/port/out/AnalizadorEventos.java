package ec.edu.mentora.attendance.application.port.out;

import ec.edu.mentora.attendance.application.evento.EventoCabecera;

/** Reads the envelope and the payload of a consumed message in the provisional JSON format. */
public interface AnalizadorEventos {

  /** Reads the identifiers every consumer needs. */
  EventoCabecera cabecera(String mensaje);

  /** Reads the payload of the event as the requested type. */
  <T> T datos(String mensaje, Class<T> tipo);
}

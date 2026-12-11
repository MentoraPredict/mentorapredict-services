package ec.edu.mentora.classroom.application.port.out;

import ec.edu.mentora.classroom.application.asistencia.ActualizarReglasInasistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.ConsultarAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.ConsultarJustificacionesRemota;
import ec.edu.mentora.classroom.application.asistencia.ConsultarResumenRemota;
import ec.edu.mentora.classroom.application.asistencia.ConsultarResumenesRemota;
import ec.edu.mentora.classroom.application.asistencia.CorregirAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.CrearJustificacionRemota;
import ec.edu.mentora.classroom.application.asistencia.DecidirJustificacionRemota;
import ec.edu.mentora.classroom.application.asistencia.JustificacionRemota;
import ec.edu.mentora.classroom.application.asistencia.PaginaAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.PaginaJustificacionesRemota;
import ec.edu.mentora.classroom.application.asistencia.PaginaResumenesRemota;
import ec.edu.mentora.classroom.application.asistencia.PaseDeListaDetalleRemoto;
import ec.edu.mentora.classroom.application.asistencia.PaseRegistradoRemoto;
import ec.edu.mentora.classroom.application.asistencia.RegistrarPaseDeListaRemota;
import ec.edu.mentora.classroom.application.asistencia.RegistroAsistenciaRemoto;
import ec.edu.mentora.classroom.application.asistencia.ReglasInasistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.ResultadoSincronizacionRemota;
import ec.edu.mentora.classroom.application.asistencia.ResumenAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.SincronizarAsistenciaRemota;
import java.util.UUID;

/**
 * Internal attendance use cases, implemented by the gRPC client.
 *
 * <p>classroom-service is the only public REST facade; this port keeps the input adapter free of
 * the wire types and lets the gRPC adapter forward the caller's validated token.
 */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
public interface AsistenciaRemota {

  RegistroAsistenciaRemoto corregir(CorregirAsistenciaRemota comando);

  PaginaAsistenciaRemota consultar(ConsultarAsistenciaRemota comando);

  ResultadoSincronizacionRemota sincronizar(SincronizarAsistenciaRemota comando);

  PaseRegistradoRemoto registrarPase(RegistrarPaseDeListaRemota comando);

  PaseDeListaDetalleRemoto obtenerDetalle(UUID sesionId, String autorizacion);

  PaginaJustificacionesRemota listarJustificaciones(ConsultarJustificacionesRemota comando);

  JustificacionRemota crearJustificacion(CrearJustificacionRemota comando);

  JustificacionRemota decidirJustificacion(DecidirJustificacionRemota comando);

  ReglasInasistenciaRemota obtenerReglas(String autorizacion);

  ReglasInasistenciaRemota actualizarReglas(ActualizarReglasInasistenciaRemota comando);

  ResumenAsistenciaRemota obtenerResumen(ConsultarResumenRemota comando);

  PaginaResumenesRemota listarResumenes(ConsultarResumenesRemota comando);
}

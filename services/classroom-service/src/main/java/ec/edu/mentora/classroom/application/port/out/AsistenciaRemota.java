package ec.edu.mentora.classroom.application.port.out;

import ec.edu.mentora.classroom.application.asistencia.AbrirPaseDeListaRemoto;
import ec.edu.mentora.classroom.application.asistencia.ConsultarAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.CorregirAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.PaginaAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.PaseDeListaRemoto;
import ec.edu.mentora.classroom.application.asistencia.RegistrarAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.RegistroAsistenciaRemoto;
import ec.edu.mentora.classroom.application.asistencia.ResultadoSincronizacionRemota;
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

  PaseDeListaRemoto abrir(AbrirPaseDeListaRemoto comando);

  PaseDeListaRemoto obtener(UUID sesionId, String autorizacion);

  PaseDeListaRemoto cerrar(UUID sesionId, String autorizacion);

  RegistroAsistenciaRemoto registrar(RegistrarAsistenciaRemota comando);

  RegistroAsistenciaRemoto corregir(CorregirAsistenciaRemota comando);

  RegistroAsistenciaRemoto obtenerRegistro(UUID registroId, String autorizacion);

  PaginaAsistenciaRemota consultar(ConsultarAsistenciaRemota comando);

  ResultadoSincronizacionRemota sincronizar(SincronizarAsistenciaRemota comando);
}

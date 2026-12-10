package ec.edu.mentora.classroom.interfaces.rest;

import ec.edu.mentora.classroom.application.asistencia.PaginaAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.PaseDeListaRemoto;
import ec.edu.mentora.classroom.application.asistencia.RegistroAsistenciaRemoto;
import ec.edu.mentora.classroom.application.asistencia.ResultadoSincronizacionRemota;
import ec.edu.mentora.classroom.application.asistencia.ResultadoSincronizacionRemota.ResultadoItemRemoto;
import ec.edu.mentora.classroom.interfaces.rest.model.EstadoAsistencia;
import ec.edu.mentora.classroom.interfaces.rest.model.PaginaAsistenciasResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.PaseDeListaResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.RegistroAsistenciaResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.ResultadoSincronizacion;
import ec.edu.mentora.classroom.interfaces.rest.model.SincronizacionResponse;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

/** Conversions between the attendance remote DTOs and the generated facade models. */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
final class AsistenciaResponses {

  private AsistenciaResponses() {}

  static PaseDeListaResponse pase(PaseDeListaRemoto pase) {
    PaseDeListaResponse respuesta =
        new PaseDeListaResponse(
            pase.id(),
            pase.aulaId(),
            pase.fecha(),
            PaseDeListaResponse.EstadoEnum.fromValue(pase.estado().name()),
            hora(pase.abiertaEn()));
    respuesta.setCerradaEn(pase.cerradaEn() == null ? null : hora(pase.cerradaEn()));
    return respuesta;
  }

  static RegistroAsistenciaResponse registro(RegistroAsistenciaRemoto registro) {
    RegistroAsistenciaResponse respuesta =
        new RegistroAsistenciaResponse(
            registro.id(),
            registro.sesionId(),
            registro.estudianteId(),
            EstadoAsistencia.fromValue(registro.estado()),
            hora(registro.registradaEn()),
            Math.toIntExact(registro.version()));
    respuesta.setDispositivoRegistradoEn(
        registro.dispositivoRegistradoEn() == null
            ? null
            : hora(registro.dispositivoRegistradoEn()));
    respuesta.setDispositivoOffsetMinutos(registro.dispositivoOffsetMinutos());
    return respuesta;
  }

  static PaginaAsistenciasResponse pagina(PaginaAsistenciaRemota pagina) {
    List<RegistroAsistenciaResponse> registros =
        pagina.registros().stream().map(AsistenciaResponses::registro).toList();
    return new PaginaAsistenciasResponse(registros, pagina.siguientePagina());
  }

  static SincronizacionResponse sincronizacion(ResultadoSincronizacionRemota resultado) {
    List<ResultadoSincronizacion> resultados =
        resultado.resultados().stream().map(AsistenciaResponses::resultado).toList();
    return new SincronizacionResponse(resultado.replayed(), resultados);
  }

  private static ResultadoSincronizacion resultado(ResultadoItemRemoto item) {
    ResultadoSincronizacion resultado =
        new ResultadoSincronizacion(
            item.estudianteId(), ResultadoSincronizacion.EstadoEnum.fromValue(item.estado()));
    resultado.setRegistroId(item.registroId());
    return resultado;
  }

  private static OffsetDateTime hora(java.time.Instant instante) {
    return OffsetDateTime.ofInstant(instante, ZoneOffset.UTC);
  }
}

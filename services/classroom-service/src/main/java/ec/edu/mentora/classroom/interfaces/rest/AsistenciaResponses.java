package ec.edu.mentora.classroom.interfaces.rest;

import ec.edu.mentora.classroom.application.asistencia.JustificacionRemota;
import ec.edu.mentora.classroom.application.asistencia.PaginaAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.PaginaJustificacionesRemota;
import ec.edu.mentora.classroom.application.asistencia.PaginaResumenesRemota;
import ec.edu.mentora.classroom.application.asistencia.PaseDeListaDetalleRemoto;
import ec.edu.mentora.classroom.application.asistencia.PaseDeListaRemoto;
import ec.edu.mentora.classroom.application.asistencia.PaseRegistradoRemoto;
import ec.edu.mentora.classroom.application.asistencia.RegistroAsistenciaRemoto;
import ec.edu.mentora.classroom.application.asistencia.ReglasInasistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.ResultadoSincronizacionRemota;
import ec.edu.mentora.classroom.application.asistencia.ResultadoSincronizacionRemota.ResultadoItemRemoto;
import ec.edu.mentora.classroom.application.asistencia.ResumenAsistenciaRemota;
import ec.edu.mentora.classroom.interfaces.rest.model.EstadoAsistencia;
import ec.edu.mentora.classroom.interfaces.rest.model.JustificacionEstado;
import ec.edu.mentora.classroom.interfaces.rest.model.JustificacionResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.PaginaAsistenciasResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.PaginaJustificacionesResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.PaginaResumenesResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.PaseDeListaDetalleResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.PaseRegistradoResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.RegistroAsistenciaResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.ReglasInasistenciaResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.ResultadoSincronizacion;
import ec.edu.mentora.classroom.interfaces.rest.model.ResumenAsistenciaResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.SincronizacionResponse;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

/** Conversions between the attendance remote DTOs and the generated facade models. */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
final class AsistenciaResponses {

  private AsistenciaResponses() {}

  static PaseRegistradoResponse paseRegistrado(PaseRegistradoRemoto registrado) {
    PaseDeListaRemoto pase = registrado.pase();
    return new PaseRegistradoResponse(
        pase.id(),
        pase.aulaId(),
        pase.fecha(),
        PaseRegistradoResponse.EstadoEnum.fromValue(pase.estado().name()),
        hora(pase.abiertaEn()),
        pase.cerradaEn() == null ? null : hora(pase.cerradaEn()),
        registrado.replayed(),
        registrado.resultados().stream().map(AsistenciaResponses::resultado).toList());
  }

  static PaseDeListaDetalleResponse detalle(PaseDeListaDetalleRemoto detalle) {
    PaseDeListaRemoto pase = detalle.pase();
    List<RegistroAsistenciaResponse> registros =
        detalle.registros().stream().map(AsistenciaResponses::registro).toList();
    return new PaseDeListaDetalleResponse(
        pase.id(),
        pase.aulaId(),
        pase.fecha(),
        PaseDeListaDetalleResponse.EstadoEnum.fromValue(pase.estado().name()),
        hora(pase.abiertaEn()),
        pase.cerradaEn() == null ? null : hora(pase.cerradaEn()),
        registros);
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

  static JustificacionResponse justificacion(JustificacionRemota item) {
    JustificacionResponse respuesta =
        new JustificacionResponse(
            item.id(),
            item.asistenciaId(),
            item.estudianteId(),
            item.representanteId(),
            item.motivo(),
            JustificacionEstado.fromValue(item.estado()),
            hora(item.solicitadaEn()));
    respuesta.setArchivoEvidenciaId(item.archivoEvidenciaId());
    respuesta.setRevisadaPor(item.revisadaPor());
    respuesta.setRevisadaEn(item.revisadaEn() == null ? null : hora(item.revisadaEn()));
    respuesta.setMotivoRechazo(item.motivoRechazo());
    return respuesta;
  }

  static PaginaJustificacionesResponse paginaJustificaciones(PaginaJustificacionesRemota pagina) {
    List<JustificacionResponse> justificaciones =
        pagina.justificaciones().stream().map(AsistenciaResponses::justificacion).toList();
    return new PaginaJustificacionesResponse(justificaciones, pagina.siguientePagina());
  }

  static ReglasInasistenciaResponse reglas(ReglasInasistenciaRemota reglas) {
    ReglasInasistenciaResponse respuesta =
        new ReglasInasistenciaResponse(
            reglas.diasCorreccion(),
            reglas.diasFaltaConsecutiva(),
            reglas.umbralPreaviso(),
            reglas.umbralCritico(),
            Math.toIntExact(reglas.version()),
            hora(reglas.actualizadaEn()));
    respuesta.setActualizadaPor(reglas.actualizadaPor());
    return respuesta;
  }

  static ResumenAsistenciaResponse resumen(ResumenAsistenciaRemota resumen) {
    ResumenAsistenciaResponse respuesta =
        new ResumenAsistenciaResponse(
            resumen.estudianteId(),
            resumen.desde(),
            resumen.hasta(),
            resumen.totalRegistros(),
            resumen.presentes(),
            resumen.atrasos(),
            resumen.faltasJustificadas(),
            resumen.faltasInjustificadas(),
            resumen.permisos(),
            resumen.porcentajeAsistencia(),
            resumen.faltasConsecutivas(),
            resumen.preaviso(),
            resumen.critico(),
            resumen.alertaAusentismo());
    respuesta.setAulaId(resumen.aulaId());
    return respuesta;
  }

  static PaginaResumenesResponse paginaResumenes(PaginaResumenesRemota pagina) {
    List<ResumenAsistenciaResponse> resumenes =
        pagina.resumenes().stream().map(AsistenciaResponses::resumen).toList();
    return new PaginaResumenesResponse(resumenes, pagina.siguientePagina());
  }

  private static ResultadoSincronizacion resultado(ResultadoItemRemoto item) {
    ResultadoSincronizacion resultado =
        new ResultadoSincronizacion(
            item.estudianteId(), ResultadoSincronizacion.EstadoEnum.fromValue(item.estado()));
    resultado.setRegistroId(item.registroId());
    return resultado;
  }

  private static OffsetDateTime hora(Instant instante) {
    return OffsetDateTime.ofInstant(instante, ZoneOffset.UTC);
  }
}

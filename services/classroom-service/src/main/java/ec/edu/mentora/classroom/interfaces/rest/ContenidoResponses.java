package ec.edu.mentora.classroom.interfaces.rest;

import ec.edu.mentora.classroom.domain.ActividadCalendario;
import ec.edu.mentora.classroom.domain.ActividadHora;
import ec.edu.mentora.classroom.domain.Anuncio;
import ec.edu.mentora.classroom.domain.ContadoresActividad;
import ec.edu.mentora.classroom.domain.Unidad;
import ec.edu.mentora.classroom.interfaces.rest.model.ActividadCalendarioResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.ActividadHoraResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.AnuncioResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.UnidadResponse;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/** Conversions between the content domain and the generated response models. */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
final class ContenidoResponses {

  private ContenidoResponses() {}

  static UnidadResponse unidad(Unidad unidad) {
    return new UnidadResponse(
            unidad.id(), unidad.aulaId(), unidad.titulo(), unidad.orden(), hora(unidad.creadaEn()))
        .descripcion(unidad.descripcion())
        .iniciaEn(unidad.iniciaEn())
        .terminaEn(unidad.terminaEn());
  }

  static AnuncioResponse anuncio(Anuncio anuncio) {
    return new AnuncioResponse(
        anuncio.id(),
        anuncio.aulaId(),
        anuncio.autorId(),
        anuncio.titulo(),
        anuncio.contenido(),
        anuncio.fijado(),
        hora(anuncio.publicadoEn()),
        hora(anuncio.actualizadoEn()));
  }

  static ActividadCalendarioResponse calendario(ActividadCalendario actividad) {
    return new ActividadCalendarioResponse(
            actividad.id(),
            actividad.aulaId(),
            actividad.titulo(),
            ActividadCalendarioResponse.TipoEnum.fromValue(actividad.tipo().name()),
            hora(actividad.inicioEn()),
            hora(actividad.finEn()),
            actividad.todoElDia(),
            actividad.creadaPor(),
            hora(actividad.creadaEn()))
        .descripcion(actividad.descripcion());
  }

  static ActividadHoraResponse actividad(ActividadHora actividad) {
    ContadoresActividad contadores = actividad.contadores();
    return new ActividadHoraResponse(
        actividad.aulaId(),
        hora(actividad.hora()),
        contadores.accesos(),
        contadores.entregasATiempo(),
        contadores.entregasTardias(),
        contadores.participaciones(),
        contadores.minutosActividad(),
        hora(actividad.actualizadaEn()));
  }

  private static OffsetDateTime hora(Instant instante) {
    return OffsetDateTime.ofInstant(instante, ZoneOffset.UTC);
  }
}

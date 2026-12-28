package ec.edu.mentora.content.interfaces.rest;

import ec.edu.mentora.content.application.ResultadoEnlaceSubida;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.SagaArchivo;
import ec.edu.mentora.content.domain.TipoContenido;
import ec.edu.mentora.content.domain.VersionContenido;
import ec.edu.mentora.content.interfaces.rest.model.ContenidoResponse;
import ec.edu.mentora.content.interfaces.rest.model.EnlaceSubidaResponse;
import ec.edu.mentora.content.interfaces.rest.model.EstadoContenido;
import ec.edu.mentora.content.interfaces.rest.model.EstadoSagaArchivo;
import ec.edu.mentora.content.interfaces.rest.model.SagaArchivoResponse;
import ec.edu.mentora.content.interfaces.rest.model.VersionContenidoResponse;
import ec.edu.mentora.platform.error.ValidationException;
import java.net.URI;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.jspecify.annotations.Nullable;

/** Maps domain records to the generated OpenAPI models. */
final class ContenidoRestMapper {

  private ContenidoRestMapper() {}

  static ContenidoResponse respuesta(Contenido contenido) {
    ContenidoResponse respuesta = new ContenidoResponse();
    respuesta.setId(contenido.id());
    respuesta.setAulaId(contenido.aulaId());
    respuesta.setUnidadId(contenido.unidadId());
    respuesta.setTitulo(contenido.titulo());
    respuesta.setDescripcion(contenido.descripcion());
    respuesta.setTipo(modelTipo(contenido.tipo()));
    respuesta.setEstado(EstadoContenido.valueOf(contenido.estado().name()));
    respuesta.setContenidoTexto(contenido.contenidoTexto());
    respuesta.setUrl(contenido.url());
    respuesta.setArchivoId(contenido.archivoId());
    respuesta.setVersion(contenido.version());
    respuesta.setUltimaVersion(contenido.ultimaVersion());
    respuesta.setCreadoEn(fecha(contenido.creadoEn()));
    respuesta.setActualizadoEn(fecha(contenido.actualizadoEn()));
    return respuesta;
  }

  static VersionContenidoResponse version(VersionContenido version) {
    VersionContenidoResponse respuesta = new VersionContenidoResponse();
    respuesta.setId(version.id());
    respuesta.setContenidoId(version.contenidoId());
    respuesta.setNumero(version.numero());
    respuesta.setTitulo(version.titulo());
    respuesta.setDescripcion(version.descripcion());
    respuesta.setTipo(modelTipo(version.tipo()));
    respuesta.setContenidoTexto(version.contenidoTexto());
    respuesta.setUrl(version.url());
    respuesta.setArchivoId(version.archivoId());
    respuesta.setPublicadoPor(version.publicadoPor());
    respuesta.setPublicadoEn(fecha(version.publicadoEn()));
    respuesta.setHashContenido(version.hashContenido());
    return respuesta;
  }

  static EnlaceSubidaResponse enlace(ResultadoEnlaceSubida resultado) {
    SagaArchivo saga = resultado.saga();
    EnlaceSubidaResponse respuesta = new EnlaceSubidaResponse();
    respuesta.setSagaId(saga.id());
    respuesta.setArchivoId(saga.archivoId());
    respuesta.setEstado(EstadoSagaArchivo.valueOf(saga.estado().name()));
    respuesta.setMetodo(EnlaceSubidaResponse.MetodoEnum.valueOf(resultado.enlace().metodo()));
    respuesta.setUrl(URI.create(resultado.enlace().url()));
    respuesta.setExpiraEn(fecha(resultado.enlace().expiraEn()));
    respuesta.setTipoMime(saga.tipoMime());
    respuesta.setTamanoBytes(saga.tamanoBytes());
    respuesta.setHashSha256(saga.hashSha256());
    return respuesta;
  }

  static SagaArchivoResponse saga(SagaArchivo saga) {
    SagaArchivoResponse respuesta = new SagaArchivoResponse();
    respuesta.setId(saga.id());
    respuesta.setContenidoId(saga.contenidoId());
    respuesta.setArchivoId(saga.archivoId());
    respuesta.setEstado(EstadoSagaArchivo.valueOf(saga.estado().name()));
    respuesta.setIntentosAnalisis(saga.intentosAnalisis());
    respuesta.setHashSha256(saga.hashSha256());
    respuesta.setTipoMime(saga.tipoMime());
    respuesta.setTamanoBytes(saga.tamanoBytes());
    respuesta.setCreadaEn(fecha(saga.creadaEn()));
    respuesta.setEnlaceExpiraEn(fecha(saga.enlaceExpiraEn()));
    respuesta.setEnlaceUsadoEn(fechaOpcional(saga.enlaceUsadoEn()));
    respuesta.setAnalisisSolicitadoEn(fechaOpcional(saga.analisisSolicitadoEn()));
    respuesta.setPlazoVeredictoEn(fecha(saga.plazoVeredictoEn()));
    respuesta.setResueltaEn(fechaOpcional(saga.resueltaEn()));
    respuesta.setMotivoCierre(saga.motivoCierre());
    respuesta.setActualizadoEn(fecha(saga.actualizadoEn()));
    return respuesta;
  }

  static TipoContenido tipo(ec.edu.mentora.content.interfaces.rest.model.TipoContenido tipo) {
    if (tipo == null) {
      throw new ValidationException("CNT-TIPO", "The content type is required");
    }
    return TipoContenido.valueOf(tipo.name());
  }

  static long versionIfMatch(String ifMatch) {
    String valor = ifMatch == null ? "" : ifMatch.trim();
    if (valor.startsWith("W/")) {
      valor = valor.substring(2);
    }
    if (valor.length() >= 2 && valor.startsWith("\"") && valor.endsWith("\"")) {
      valor = valor.substring(1, valor.length() - 1);
    }
    try {
      long version = Long.parseLong(valor);
      if (version < 0) {
        throw new NumberFormatException("negative");
      }
      return version;
    } catch (NumberFormatException exception) {
      throw new ValidationException(
          "CNT-IF-MATCH", "The If-Match header must carry the current content version");
    }
  }

  private static ec.edu.mentora.content.interfaces.rest.model.TipoContenido modelTipo(
      TipoContenido tipo) {
    return ec.edu.mentora.content.interfaces.rest.model.TipoContenido.valueOf(tipo.name());
  }

  private static OffsetDateTime fecha(Instant instante) {
    return OffsetDateTime.ofInstant(instante, ZoneOffset.UTC);
  }

  private static @Nullable OffsetDateTime fechaOpcional(@Nullable Instant instante) {
    return instante == null ? null : fecha(instante);
  }
}

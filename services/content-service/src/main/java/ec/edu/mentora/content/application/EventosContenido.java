package ec.edu.mentora.content.application;

import ec.edu.mentora.content.application.port.out.OutboxEvent;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.Cuarentena;
import ec.edu.mentora.content.domain.SagaArchivo;
import ec.edu.mentora.content.domain.VersionContenido;
import ec.edu.mentora.platform.correlation.CorrelationContext;
import ec.edu.mentora.platform.id.IdGenerator;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Builds the CNT outbox events of {@code mp.cnt.contenido.v1} and the file-service commands of
 * {@code mp.fil.cmd.v1}.
 *
 * <p>Payloads carry references and timestamps only: never file bytes, object keys, paths or
 * personal data of students.
 */
@Component
public class EventosContenido {

  static final String AGREGADO_CONTENIDO = "Contenido";
  static final String AGREGADO_ARCHIVO = "Archivo";
  static final String TIPO_PUBLICADO = "ContenidoPublicado";
  static final String TIPO_VERSIONADO = "ContenidoVersionado";
  static final String TIPO_CUARENTENA = "ContenidoEnCuarentena";
  static final String TIPO_ANALIZAR_ARCHIVO = "CMD-FIL-AnalizarArchivo";

  private final IdGenerator ids;

  public EventosContenido(IdGenerator ids) {
    this.ids = ids;
  }

  public OutboxEvent contenidoPublicado(
      UUID tenantId, Contenido contenido, VersionContenido version) {
    Map<String, Object> datos = datosPublicacion(contenido, version);
    return evento(tenantId, contenido.id(), TIPO_PUBLICADO, version.publicadoEn(), datos);
  }

  /** Asks file-service to analyze the uploaded file of the saga. */
  public OutboxEvent comandoAnalizarArchivo(
      UUID tenantId, SagaArchivo saga, int intento, Instant momento) {
    Map<String, Object> datos = new LinkedHashMap<>();
    datos.put("archivoId", saga.archivoId());
    datos.put("contenidoId", saga.contenidoId());
    datos.put("tipoMime", saga.tipoMime());
    datos.put("tamanoBytes", saga.tamanoBytes());
    datos.put("hashSha256", saga.hashSha256());
    datos.put("intento", intento);
    datos.put("solicitadoEn", momento.toEpochMilli());
    return evento(
        tenantId,
        TopicosCnt.CMD_FIL,
        AGREGADO_ARCHIVO,
        saga.archivoId(),
        TIPO_ANALIZAR_ARCHIVO,
        momento,
        datos);
  }

  public OutboxEvent contenidoVersionado(
      UUID tenantId, Contenido contenido, VersionContenido version) {
    Map<String, Object> datos = new LinkedHashMap<>();
    datos.put("contenidoId", contenido.id());
    datos.put("aulaId", contenido.aulaId());
    datos.put("numeroVersion", version.numero());
    datos.put("archivoId", version.archivoId());
    datos.put("publicadoEn", version.publicadoEn().toEpochMilli());
    return evento(tenantId, contenido.id(), TIPO_VERSIONADO, version.publicadoEn(), datos);
  }

  public OutboxEvent contenidoEnCuarentena(
      UUID tenantId, Contenido contenido, Cuarentena cuarentena) {
    Map<String, Object> datos = new LinkedHashMap<>();
    datos.put("contenidoId", contenido.id());
    datos.put("aulaId", contenido.aulaId());
    datos.put("archivoId", cuarentena.archivoId());
    datos.put("motivo", cuarentena.motivo());
    datos.put("puestoEnCuarentenaEn", cuarentena.creadaEn().toEpochMilli());
    return evento(tenantId, contenido.id(), TIPO_CUARENTENA, cuarentena.creadaEn(), datos);
  }

  private static Map<String, Object> datosPublicacion(
      Contenido contenido, VersionContenido version) {
    Map<String, Object> datos = new LinkedHashMap<>();
    datos.put("contenidoId", contenido.id());
    datos.put("aulaId", contenido.aulaId());
    datos.put("unidadId", contenido.unidadId());
    datos.put("tipoContenido", contenido.tipo().name());
    datos.put("numeroVersion", version.numero());
    datos.put("archivoId", version.archivoId());
    datos.put("publicadoEn", version.publicadoEn().toEpochMilli());
    return datos;
  }

  @SuppressWarnings("checkstyle:ParameterNumber")
  private OutboxEvent evento(
      UUID tenantId, UUID contenidoId, String tipo, Instant momento, Map<String, Object> datos) {
    return evento(
        tenantId, TopicosCnt.CONTENIDO, AGREGADO_CONTENIDO, contenidoId, tipo, momento, datos);
  }

  @SuppressWarnings("checkstyle:ParameterNumber")
  private OutboxEvent evento(
      UUID tenantId,
      String topico,
      String agregadoTipo,
      UUID agregadoId,
      String tipo,
      Instant momento,
      Map<String, Object> datos) {
    return new OutboxEvent(
        tenantId,
        ids.newId(),
        agregadoTipo,
        agregadoId,
        tipo,
        topico,
        correlacion(),
        momento,
        datos);
  }

  private static String correlacion() {
    return CorrelationContext.current().orElseGet(() -> UUID.randomUUID().toString());
  }
}

package ec.edu.mentora.content.infrastructure.kafka;

import ec.edu.mentora.content.application.ProcesadorEventosCnt;
import ec.edu.mentora.content.infrastructure.kafka.AnalizadorEventosCnt.EventoEntrante;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Kafka input adapter of the AUL and FIL topics consumed by CNT. */
@SuppressWarnings({"checkstyle:ClassFanOutComplexity", "StringConcatToTextBlock"})
@Component
public class ConsumidorCntKafka {

  private static final Logger LOG = LoggerFactory.getLogger(ConsumidorCntKafka.class);

  private final AnalizadorEventosCnt analizador;
  private final ProcesadorEventosCnt procesador;

  public ConsumidorCntKafka(AnalizadorEventosCnt analizador, ProcesadorEventosCnt procesador) {
    this.analizador = analizador;
    this.procesador = procesador;
  }

  @KafkaListener(topics = "${cnt.eventos.topicos.unidad}", groupId = "${cnt.eventos.grupos.unidad}")
  public void consumirUnidad(ConsumerRecord<String, String> registro) {
    String valor = registro.value();
    if (valor == null) {
      return;
    }
    UUID eventoId;
    UUID tenantId;
    UUID unidadId;
    UUID aulaId;
    String titulo;
    int orden;
    Instant publicadaEn;
    try {
      EventoEntrante evento = analizador.parsear(valor);
      if (!AnalizadorEventosCnt.esTipo(evento.tipo(), "UnidadPublicada")) {
        return;
      }
      eventoId = evento.id();
      tenantId = evento.tenantId();
      var datos = evento.datos();
      unidadId = UUID.fromString(AnalizadorEventosCnt.textoRequerido(datos, "unidadId"));
      aulaId = UUID.fromString(AnalizadorEventosCnt.textoRequerido(datos, "aulaId"));
      titulo = AnalizadorEventosCnt.textoRequerido(datos, "titulo");
      Long ordenLeido = AnalizadorEventosCnt.largo(datos, "orden");
      orden = ordenLeido == null ? 0 : ordenLeido.intValue();
      publicadaEn = AnalizadorEventosCnt.instante(datos, evento.ocurridoEn(), "publicadaEn");
    } catch (RuntimeException invalido) {
      LOG.warn("Ignoring invalid UnidadPublicada event: {}", invalido.getMessage());
      return;
    }
    procesador.procesarUnidadPublicada(
        eventoId, tenantId, unidadId, aulaId, titulo, orden, publicadaEn);
  }

  @KafkaListener(topics = "${cnt.eventos.topicos.aula}", groupId = "${cnt.eventos.grupos.aula}")
  public void consumirAula(ConsumerRecord<String, String> registro) {
    String valor = registro.value();
    if (valor == null) {
      return;
    }
    EventoEntrante evento;
    try {
      evento = analizador.parsear(valor);
    } catch (RuntimeException invalido) {
      LOG.warn("Ignoring invalid Aula event: {}", invalido.getMessage());
      return;
    }
    if (AnalizadorEventosCnt.esTipo(evento.tipo(), "AulaCreada")) {
      procesarAulaCreada(evento);
    } else if (AnalizadorEventosCnt.esTipo(evento.tipo(), "AulaCerrada")) {
      procesarAulaCerrada(evento);
    }
  }

  private void procesarAulaCreada(EventoEntrante evento) {
    UUID aulaId;
    UUID docenteId;
    String nombre;
    String estado;
    try {
      var datos = evento.datos();
      aulaId = UUID.fromString(AnalizadorEventosCnt.textoRequerido(datos, "aulaId"));
      docenteId = UUID.fromString(AnalizadorEventosCnt.textoRequerido(datos, "docenteId"));
      String nombreLeido = AnalizadorEventosCnt.texto(datos, "nombre");
      nombre = nombreLeido == null ? "" : nombreLeido;
      String estadoLeido = AnalizadorEventosCnt.texto(datos, "estado");
      estado = estadoLeido == null ? "ACTIVA" : estadoLeido;
    } catch (RuntimeException invalido) {
      LOG.warn("Ignoring invalid AulaCreada event: {}", invalido.getMessage());
      return;
    }
    procesador.procesarAulaCreada(
        evento.id(), evento.tenantId(), aulaId, docenteId, nombre, estado);
  }

  private void procesarAulaCerrada(EventoEntrante evento) {
    UUID aulaId;
    Instant cerradaEn;
    try {
      var datos = evento.datos();
      aulaId = UUID.fromString(AnalizadorEventosCnt.textoRequerido(datos, "aulaId"));
      cerradaEn = AnalizadorEventosCnt.instante(datos, evento.ocurridoEn(), "cerradaEn");
    } catch (RuntimeException invalido) {
      LOG.warn("Ignoring invalid AulaCerrada event: {}", invalido.getMessage());
      return;
    }
    procesador.procesarAulaCerrada(evento.id(), evento.tenantId(), aulaId, cerradaEn);
  }

  @KafkaListener(
      topics = "${cnt.eventos.topicos.archivo}",
      groupId = "${cnt.eventos.grupos.archivo}")
  public void consumirArchivo(ConsumerRecord<String, String> registro) {
    String valor = registro.value();
    if (valor == null) {
      return;
    }
    Optional<ArchivoEntrante> archivo;
    try {
      archivo = interpretarArchivo(valor);
    } catch (RuntimeException invalido) {
      LOG.warn("Ignoring invalid Archivo event: {}", invalido.getMessage());
      return;
    }
    archivo.ifPresent(this::procesarArchivo);
  }

  private Optional<ArchivoEntrante> interpretarArchivo(String valor) {
    EventoEntrante evento = analizador.parsear(valor);
    var datos = evento.datos();
    if (AnalizadorEventosCnt.esTipo(evento.tipo(), "ArchivoSubido")) {
      return Optional.of(
          new ArchivoEntrante(
              evento.id(),
              evento.tenantId(),
              UUID.fromString(AnalizadorEventosCnt.textoRequerido(datos, "archivoId")),
              AnalizadorEventosCnt.texto(datos, "tipoMime", "mime", "contentType"),
              AnalizadorEventosCnt.largo(datos, "tamanoBytes", "tamano", "size"),
              AnalizadorEventosCnt.texto(datos, "estadoRevision"),
              null,
              AnalizadorEventosCnt.instante(datos, evento.ocurridoEn(), "subidoEn"),
              false));
    }
    if (AnalizadorEventosCnt.esTipo(evento.tipo(), "ArchivoEliminado")) {
      return Optional.of(
          new ArchivoEntrante(
              evento.id(),
              evento.tenantId(),
              UUID.fromString(AnalizadorEventosCnt.textoRequerido(datos, "archivoId")),
              null,
              null,
              null,
              AnalizadorEventosCnt.texto(datos, "motivo", "razon"),
              AnalizadorEventosCnt.instante(datos, evento.ocurridoEn(), "eliminadoEn"),
              true));
    }
    return Optional.empty();
  }

  private void procesarArchivo(ArchivoEntrante archivo) {
    if (archivo.eliminado()) {
      procesador.procesarArchivoEliminado(
          archivo.eventoId(),
          archivo.tenantId(),
          archivo.archivoId(),
          archivo.motivo(),
          archivo.momento());
    } else {
      procesador.procesarArchivoSubido(
          archivo.eventoId(),
          archivo.tenantId(),
          archivo.archivoId(),
          archivo.mime(),
          archivo.tamano(),
          archivo.estadoRevision(),
          archivo.momento());
    }
  }

  @SuppressWarnings("checkstyle:ParameterNumber")
  private record ArchivoEntrante(
      UUID eventoId,
      UUID tenantId,
      UUID archivoId,
      @Nullable String mime,
      @Nullable Long tamano,
      @Nullable String estadoRevision,
      @Nullable String motivo,
      Instant momento,
      boolean eliminado) {}
}

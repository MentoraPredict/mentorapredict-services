package ec.edu.mentora.assignment.infrastructure.kafka;

import ec.edu.mentora.assignment.application.ProcesadorEventosAsg;
import ec.edu.mentora.assignment.infrastructure.kafka.AnalizadorEventosAsg.EventoEntrante;
import java.time.Instant;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Kafka input adapter of the AUL topics consumed by ASG. */
@SuppressWarnings({"checkstyle:ClassFanOutComplexity", "StringConcatToTextBlock"})
@Component
public class ConsumidorAsgKafka {

  private static final Logger LOG = LoggerFactory.getLogger(ConsumidorAsgKafka.class);

  private final AnalizadorEventosAsg analizador;
  private final ProcesadorEventosAsg procesador;

  public ConsumidorAsgKafka(AnalizadorEventosAsg analizador, ProcesadorEventosAsg procesador) {
    this.analizador = analizador;
    this.procesador = procesador;
  }

  @KafkaListener(topics = "${asg.eventos.topicos.unidad}", groupId = "${asg.eventos.grupos.unidad}")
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
      if (!AnalizadorEventosAsg.esTipo(evento.tipo(), "UnidadPublicada")) {
        return;
      }
      eventoId = evento.id();
      tenantId = evento.tenantId();
      var datos = evento.datos();
      unidadId = UUID.fromString(AnalizadorEventosAsg.textoRequerido(datos, "unidadId"));
      aulaId = UUID.fromString(AnalizadorEventosAsg.textoRequerido(datos, "aulaId"));
      titulo = AnalizadorEventosAsg.textoRequerido(datos, "titulo");
      Long ordenLeido = AnalizadorEventosAsg.largo(datos, "orden");
      orden = ordenLeido == null ? 0 : ordenLeido.intValue();
      publicadaEn = AnalizadorEventosAsg.instante(datos, evento.ocurridoEn(), "publicadaEn");
    } catch (RuntimeException invalido) {
      LOG.warn("Ignoring invalid UnidadPublicada event: {}", invalido.getMessage());
      return;
    }
    procesador.procesarUnidadPublicada(
        eventoId, tenantId, unidadId, aulaId, titulo, orden, publicadaEn);
  }

  @KafkaListener(topics = "${asg.eventos.topicos.aula}", groupId = "${asg.eventos.grupos.aula}")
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
    if (AnalizadorEventosAsg.esTipo(evento.tipo(), "AulaCreada")) {
      procesarAulaCreada(evento);
    } else if (AnalizadorEventosAsg.esTipo(evento.tipo(), "AulaCerrada")) {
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
      aulaId = UUID.fromString(AnalizadorEventosAsg.textoRequerido(datos, "aulaId"));
      docenteId = UUID.fromString(AnalizadorEventosAsg.textoRequerido(datos, "docenteId"));
      String nombreLeido = AnalizadorEventosAsg.texto(datos, "nombre");
      nombre = nombreLeido == null ? "" : nombreLeido;
      String estadoLeido = AnalizadorEventosAsg.texto(datos, "estado");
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
      aulaId = UUID.fromString(AnalizadorEventosAsg.textoRequerido(datos, "aulaId"));
      cerradaEn = AnalizadorEventosAsg.instante(datos, evento.ocurridoEn(), "cerradaEn");
    } catch (RuntimeException invalido) {
      LOG.warn("Ignoring invalid AulaCerrada event: {}", invalido.getMessage());
      return;
    }
    procesador.procesarAulaCerrada(evento.id(), evento.tenantId(), aulaId, cerradaEn);
  }
}

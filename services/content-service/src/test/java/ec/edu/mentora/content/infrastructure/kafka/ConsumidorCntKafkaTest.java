package ec.edu.mentora.content.infrastructure.kafka;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import ec.edu.mentora.content.application.ProcesadorEventosCnt;
import java.time.Instant;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** Routing and defensive parsing of the consumed AUL and FIL records. */
@SuppressWarnings("NullAway") // Null record values are one of the cases under test.
class ConsumidorCntKafkaTest {

  private static final UUID EVENT = UUID.fromString("0190f2b4-0000-7000-8000-000000000901");
  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID UNIDAD = UUID.fromString("0190f2b4-0000-7000-8000-0000000000b1");
  private static final UUID AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID DOCENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final UUID ARCHIVO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000f1");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:00:00Z");

  private final ProcesadorEventosCnt procesador = mock(ProcesadorEventosCnt.class);
  private final ConsumidorCntKafka consumidor =
      new ConsumidorCntKafka(new AnalizadorEventosCnt(JsonMapper.builder().build()), procesador);

  @Test
  void aPublishedUnitIsForwardedToTheProcessor() {
    consumidor.consumirUnidad(
        registro(
            "UnidadPublicada",
            "{\"unidadId\":\""
                + UNIDAD
                + "\",\"aulaId\":\""
                + AULA
                + "\",\"titulo\":\"Unidad 1\",\"orden\":2,\"publicadaEn\":\""
                + AHORA
                + "\"}"));

    verify(procesador).procesarUnidadPublicada(EVENT, TENANT, UNIDAD, AULA, "Unidad 1", 2, AHORA);
  }

  @Test
  void aCreatedClassroomIsForwardedWithDefaultNameAndState() {
    consumidor.consumirAula(
        registro("AulaCreada", "{\"aulaId\":\"" + AULA + "\",\"docenteId\":\"" + DOCENTE + "\"}"));

    verify(procesador).procesarAulaCreada(EVENT, TENANT, AULA, DOCENTE, "", "ACTIVA");
  }

  @Test
  void aClosedClassroomIsForwardedToTheProcessor() {
    consumidor.consumirAula(
        registro("AulaCerrada", "{\"aulaId\":\"" + AULA + "\",\"cerradaEn\":\"" + AHORA + "\"}"));

    verify(procesador).procesarAulaCerrada(EVENT, TENANT, AULA, AHORA);
  }

  @Test
  void fileUploadedAndRemovedEventsAreForwarded() {
    consumidor.consumirArchivo(
        registro(
            "ArchivoSubido",
            "{\"archivoId\":\""
                + ARCHIVO
                + "\",\"mime\":\"application/pdf\",\"size\":2048,\"estadoRevision\":\"CUARENTENA\"}"));
    consumidor.consumirArchivo(
        registro("ArchivoEliminado", "{\"archivoId\":\"" + ARCHIVO + "\",\"razon\":\"Retirado\"}"));

    verify(procesador)
        .procesarArchivoSubido(
            EVENT, TENANT, ARCHIVO, "application/pdf", 2048L, "CUARENTENA", AHORA);
    verify(procesador).procesarArchivoEliminado(EVENT, TENANT, ARCHIVO, "Retirado", AHORA);
  }

  @Test
  void otherEventsNullValuesAndInvalidPayloadsAreIgnored() {
    consumidor.consumirUnidad(registro("OtraCosa", "{}"));
    consumidor.consumirAula(registro("OtraCosa", "{}"));
    consumidor.consumirArchivo(registro("OtraCosa", "{}"));
    consumidor.consumirUnidad(new ConsumerRecord<>("t", 0, 0L, "k", null));
    consumidor.consumirAula(new ConsumerRecord<>("t", 0, 0L, "k", null));
    consumidor.consumirArchivo(new ConsumerRecord<>("t", 0, 0L, "k", null));
    consumidor.consumirUnidad(registro("UnidadPublicada", "{"));
    consumidor.consumirAula(registro("AulaCreada", "{\"aulaId\":\"no-uuid\"}"));
    consumidor.consumirAula(registro("AulaCerrada", "{\"aulaId\":\"no-uuid\"}"));
    consumidor.consumirArchivo(registro("ArchivoSubido", "{}"));

    verifyNoInteractions(procesador);
  }

  @Test
  void anErrorFromTheProcessorIsPropagatedSoTheRecordIsRetried() {
    org.mockito.Mockito.doThrow(new IllegalStateException("db down"))
        .when(procesador)
        .procesarUnidadPublicada(any(), any(), any(), any(), anyString(), anyInt(), any());

    org.assertj.core.api.Assertions.assertThatThrownBy(
            () ->
                consumidor.consumirUnidad(
                    registro(
                        "UnidadPublicada",
                        "{\"unidadId\":\""
                            + UNIDAD
                            + "\",\"aulaId\":\""
                            + AULA
                            + "\",\"titulo\":\"Unidad 1\"}")))
        .isInstanceOf(IllegalStateException.class);
    verify(procesador, never())
        .procesarAulaCreada(any(), any(), any(), any(), anyString(), anyString());
  }

  @Test
  void anErrorFromTheProcessorOnAClosedClassroomIsPropagatedSoTheRecordIsRetried() {
    org.mockito.Mockito.doThrow(new IllegalStateException("db down"))
        .when(procesador)
        .procesarAulaCerrada(any(), any(), any(), any());

    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> consumidor.consumirAula(registro("AulaCerrada", "{\"aulaId\":\"" + AULA + "\"}")))
        .isInstanceOf(IllegalStateException.class);
  }

  private static ConsumerRecord<String, String> registro(String tipo, String data) {
    String valor =
        "{\"id\":\""
            + EVENT
            + "\",\"type\":\""
            + tipo
            + "\",\"tenantId\":\""
            + TENANT
            + "\",\"time\":\""
            + AHORA
            + "\",\"data\":"
            + data
            + "}";
    return new ConsumerRecord<>("t", 0, 0L, "k", valor);
  }
}

package ec.edu.mentora.content.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.content.application.port.out.OutboxEvent;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.Cuarentena;
import ec.edu.mentora.content.domain.SagaArchivo;
import ec.edu.mentora.content.domain.TipoContenido;
import ec.edu.mentora.content.domain.VersionContenido;
import ec.edu.mentora.platform.correlation.CorrelationContext;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** The CNT outbox events name their topic and carry references only, never content or bytes. */
@SuppressWarnings("NullAway")
class EventosContenidoTest {

  private static final UUID EVENTO = UUID.fromString("0190f2b4-0000-7000-8000-000000000901");
  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID UNIDAD = UUID.fromString("0190f2b4-0000-7000-8000-0000000000b1");
  private static final UUID CONTENIDO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000c1");
  private static final UUID VERSION = UUID.fromString("0190f2b4-0000-7000-8000-0000000000d1");
  private static final UUID AUTOR = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final UUID ARCHIVO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000f1");
  private static final UUID SAGA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000f2");
  private static final Instant ANTES = Instant.parse("2026-09-01T12:00:00Z");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:05:00Z");

  private final EventosContenido eventos = new EventosContenido(() -> EVENTO);

  @AfterEach
  void limpiar() {
    CorrelationContext.clear();
  }

  @Test
  void contenidoPublicadoCarriesTheSnapshotSummaryOnTheContentTopic() {
    CorrelationContext.set("corr-2026-0001");
    Contenido publicado = contenido(TipoContenido.ARCHIVO, ARCHIVO);
    VersionContenido version = VersionContenido.desde(VERSION, publicado, 1, AUTOR, AHORA);

    OutboxEvent evento = eventos.contenidoPublicado(TENANT, publicado, version);

    assertThat(evento.id()).isEqualTo(EVENTO);
    assertThat(evento.tenantId()).isEqualTo(TENANT);
    assertThat(evento.agregadoTipo()).isEqualTo("Contenido");
    assertThat(evento.agregadoId()).isEqualTo(CONTENIDO);
    assertThat(evento.tipo()).isEqualTo("ContenidoPublicado");
    assertThat(evento.topico()).isEqualTo("mp.cnt.contenido.v1");
    assertThat(evento.correlationId()).isEqualTo("corr-2026-0001");
    assertThat(evento.ocurridoEn()).isEqualTo(AHORA);
    assertThat(evento.datos())
        .containsEntry("contenidoId", CONTENIDO)
        .containsEntry("aulaId", AULA)
        .containsEntry("unidadId", UNIDAD)
        .containsEntry("tipoContenido", "ARCHIVO")
        .containsEntry("numeroVersion", 1)
        .containsEntry("archivoId", ARCHIVO)
        .containsEntry("publicadoEn", AHORA.toEpochMilli())
        .doesNotContainKeys("titulo", "descripcion", "contenidoTexto", "url");
  }

  @Test
  void contenidoVersionadoOnlyCarriesTheVersionNumberAndFileReference() {
    Contenido publicado = contenido(TipoContenido.TEXTO, null);
    VersionContenido version = VersionContenido.desde(VERSION, publicado, 3, AUTOR, AHORA);

    OutboxEvent evento = eventos.contenidoVersionado(TENANT, publicado, version);

    assertThat(evento.tipo()).isEqualTo("ContenidoVersionado");
    assertThat(evento.topico()).isEqualTo("mp.cnt.contenido.v1");
    assertThat(evento.correlationId()).isNotBlank();
    assertThat(evento.agregadoId()).isEqualTo(CONTENIDO);
    assertThat(evento.datos())
        .containsOnlyKeys("contenidoId", "aulaId", "numeroVersion", "archivoId", "publicadoEn")
        .containsEntry("contenidoId", CONTENIDO)
        .containsEntry("aulaId", AULA)
        .containsEntry("numeroVersion", 3)
        .containsEntry("archivoId", null)
        .containsEntry("publicadoEn", AHORA.toEpochMilli());
  }

  @Test
  void contenidoEnCuarentenaCarriesTheReasonAndTime() {
    CorrelationContext.set("corr-2026-0002");

    Contenido contenido =
        Contenido.nuevo(
            CONTENIDO,
            TENANT,
            AULA,
            UUID.fromString("0190f2b4-0000-7000-8000-0000000000b1"),
            "Guia",
            null,
            TipoContenido.ARCHIVO,
            null,
            null,
            ARCHIVO,
            UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1"),
            AHORA);
    Cuarentena cuarentena =
        new Cuarentena(
            UUID.fromString("0190f2b4-0000-7000-8000-000000000902"),
            TENANT,
            CONTENIDO,
            ARCHIVO,
            "Antivirus rejected the file",
            EVENTO,
            AHORA);
    OutboxEvent evento = eventos.contenidoEnCuarentena(TENANT, contenido, cuarentena);

    assertThat(evento.tipo()).isEqualTo("ContenidoEnCuarentena");
    assertThat(evento.topico()).isEqualTo("mp.cnt.contenido.v1");
    assertThat(evento.agregadoId()).isEqualTo(CONTENIDO);
    assertThat(evento.correlationId()).isEqualTo("corr-2026-0002");
    assertThat(evento.ocurridoEn()).isEqualTo(AHORA);
    assertThat(evento.datos())
        .containsOnlyKeys("contenidoId", "aulaId", "archivoId", "motivo", "puestoEnCuarentenaEn")
        .containsEntry("contenidoId", CONTENIDO)
        .containsEntry("aulaId", AULA)
        .containsEntry("archivoId", ARCHIVO)
        .containsEntry("motivo", "Antivirus rejected the file")
        .containsEntry("puestoEnCuarentenaEn", AHORA.toEpochMilli());
  }

  @Test
  void comandoAnalizarArchivoGoesToFileServiceWithTheSagaReferenceOnly() {
    SagaArchivo saga =
        SagaArchivo.emitida(
            SAGA,
            TENANT,
            CONTENIDO,
            ARCHIVO,
            "b".repeat(64),
            "application/pdf",
            2048L,
            ANTES,
            AHORA,
            AHORA.plusSeconds(300));

    OutboxEvent evento = eventos.comandoAnalizarArchivo(TENANT, saga, 2, AHORA);

    assertThat(evento.id()).isEqualTo(EVENTO);
    assertThat(evento.tenantId()).isEqualTo(TENANT);
    assertThat(evento.agregadoTipo()).isEqualTo("Archivo");
    assertThat(evento.agregadoId()).isEqualTo(ARCHIVO);
    assertThat(evento.tipo()).isEqualTo("CMD-FIL-AnalizarArchivo");
    assertThat(evento.topico()).isEqualTo("mp.fil.cmd.v1");
    assertThat(evento.correlationId()).isNotBlank();
    assertThat(evento.ocurridoEn()).isEqualTo(AHORA);
    assertThat(evento.datos())
        .containsOnlyKeys(
            "archivoId",
            "contenidoId",
            "tipoMime",
            "tamanoBytes",
            "hashSha256",
            "intento",
            "solicitadoEn")
        .containsEntry("archivoId", ARCHIVO)
        .containsEntry("contenidoId", CONTENIDO)
        .containsEntry("tipoMime", "application/pdf")
        .containsEntry("tamanoBytes", 2048L)
        .containsEntry("hashSha256", "b".repeat(64))
        .containsEntry("intento", 2)
        .containsEntry("solicitadoEn", AHORA.toEpochMilli());
  }

  @Test
  void anOutboxEventRequiresItsIdentityAndTopic() {
    assertThatThrownBy(
            () ->
                new OutboxEvent(
                    TENANT,
                    EVENTO,
                    "Contenido",
                    CONTENIDO,
                    " ",
                    "mp.cnt.contenido.v1",
                    "c",
                    AHORA,
                    java.util.Map.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private static Contenido contenido(TipoContenido tipo, UUID archivoId) {
    Contenido borrador =
        Contenido.nuevo(
            CONTENIDO,
            TENANT,
            AULA,
            UNIDAD,
            "Titulo",
            "Descripcion",
            tipo,
            tipo == TipoContenido.TEXTO ? "Texto" : null,
            tipo == TipoContenido.ENLACE ? "https://mentora.example/x" : null,
            tipo == TipoContenido.ARCHIVO ? archivoId : null,
            AUTOR,
            ANTES);
    return borrador.enviarARevision(ANTES).publicar(1, ANTES);
  }
}

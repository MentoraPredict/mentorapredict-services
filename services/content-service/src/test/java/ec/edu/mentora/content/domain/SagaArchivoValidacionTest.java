package ec.edu.mentora.content.domain;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

/** Constructor invariants of {@link SagaArchivo}: identity, bounds and terminal closure. */
@SuppressWarnings({"NullAway", "checkstyle:ParameterNumber"})
class SagaArchivoValidacionTest {

  private static final UUID ID = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000002");
  private static final UUID CONTENIDO = UUID.fromString("0190f2b4-0000-7000-8000-000000000003");
  private static final UUID ARCHIVO = UUID.fromString("0190f2b4-0000-7000-8000-000000000004");
  private static final String HASH =
      "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
  private static final Instant AHORA = Instant.parse("2026-09-01T12:00:00Z");
  private static final Instant EXPIRA = AHORA.plusSeconds(300);
  private static final Instant PLAZO = AHORA.plusSeconds(600);

  @Test
  void rejectsAMissingIdentityNegativeVersionOrBadHashAndType() {
    rechaza(() -> saga(null, TENANT, CONTENIDO, ARCHIVO, 0L, HASH, "image/png", 1L, 0), "identity");
    rechaza(() -> saga(ID, TENANT, CONTENIDO, ARCHIVO, -1L, HASH, "image/png", 1L, 0), "negative");
    rechaza(() -> saga(ID, TENANT, CONTENIDO, ARCHIVO, 0L, "abc", "image/png", 1L, 0), "SHA-256");
    rechaza(() -> saga(ID, TENANT, CONTENIDO, ARCHIVO, 0L, HASH, " ", 1L, 0), "MIME");
    rechaza(() -> saga(ID, TENANT, CONTENIDO, ARCHIVO, 0L, HASH, "x".repeat(201), 1L, 0), "MIME");
    rechaza(() -> saga(ID, TENANT, CONTENIDO, ARCHIVO, 0L, HASH, "image/png", 0L, 0), "size");
    rechaza(() -> saga(ID, TENANT, CONTENIDO, ARCHIVO, 0L, HASH, "image/png", 1L, -1), "count");
  }

  @Test
  void rejectsDeadlinesOrUpdatesThatPrecedeTheSaga() {
    rechaza(
        () -> conEstado(EstadoSagaArchivo.ENLACE_EMITIDO, AHORA.minusSeconds(1), null, null, null),
        "deadlines");
    rechaza(() -> conPlazoActualizado(AHORA.minusSeconds(1)), "update");
    rechaza(() -> conUso(EXPIRA.plusSeconds(1)), "validity window");
    rechaza(() -> conUso(EXPIRA), "validity window");
    rechaza(() -> conUso(AHORA.minusSeconds(1)), "validity window");
    rechaza(() -> conUso(AHORA.minusMillis(1)), "validity window");
  }

  @Test
  void rejectsAnOpenSagaWithClosingVerdictFields() {
    rechaza(() -> conCierre(EstadoSagaArchivo.ENLACE_EMITIDO, AHORA, null), "open");
    rechaza(() -> conCierre(EstadoSagaArchivo.EN_ANALISIS, null, "motivo"), "open");
  }

  @Test
  void rejectsResolvedSagasWithoutResolutionTimeOrWithUnexpectedReason() {
    rechaza(() -> conCierre(EstadoSagaArchivo.PUBLICADO, null, null), "resolution time");
    rechaza(() -> conCierre(EstadoSagaArchivo.PUBLICADO, AHORA, "bad"), "quarantine reason");
    rechaza(() -> conCierre(EstadoSagaArchivo.EN_CUARENTENA, AHORA, null), "reason");
    rechaza(() -> conCierre(EstadoSagaArchivo.EN_CUARENTENA, AHORA, " "), "reason");
    rechaza(() -> conCierre(EstadoSagaArchivo.EN_CUARENTENA, AHORA, "x".repeat(501)), "reason");
  }

  private static void rechaza(ThrowingCallable accion, String mensaje) {
    assertThatThrownBy(accion)
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining(mensaje);
  }

  private static SagaArchivo conUso(Instant uso) {
    return new SagaArchivo(
        ID,
        TENANT,
        CONTENIDO,
        ARCHIVO,
        EstadoSagaArchivo.ENLACE_EMITIDO,
        0L,
        HASH,
        "image/png",
        1L,
        0,
        AHORA,
        EXPIRA,
        uso,
        null,
        PLAZO,
        null,
        null,
        AHORA);
  }

  private static SagaArchivo conPlazoActualizado(Instant actualizado) {
    return new SagaArchivo(
        ID,
        TENANT,
        CONTENIDO,
        ARCHIVO,
        EstadoSagaArchivo.ENLACE_EMITIDO,
        0L,
        HASH,
        "image/png",
        1L,
        0,
        AHORA,
        EXPIRA,
        null,
        null,
        PLAZO,
        null,
        null,
        actualizado);
  }

  private static SagaArchivo conCierre(
      EstadoSagaArchivo estado, Instant resueltaEn, String motivo) {
    return new SagaArchivo(
        ID,
        TENANT,
        CONTENIDO,
        ARCHIVO,
        estado,
        0L,
        HASH,
        "image/png",
        1L,
        1,
        AHORA,
        EXPIRA,
        null,
        null,
        PLAZO,
        resueltaEn,
        motivo,
        AHORA);
  }

  private static SagaArchivo conEstado(
      EstadoSagaArchivo estado, Instant plazo, Instant uso, Instant resuelta, String motivo) {
    return new SagaArchivo(
        ID,
        TENANT,
        CONTENIDO,
        ARCHIVO,
        estado,
        0L,
        HASH,
        "image/png",
        1L,
        0,
        AHORA,
        EXPIRA,
        uso,
        null,
        plazo,
        resuelta,
        motivo,
        AHORA);
  }

  private static SagaArchivo saga(
      UUID id,
      UUID tenantId,
      UUID contenidoId,
      UUID archivoId,
      long version,
      String hash,
      String mime,
      long tamano,
      int intentos) {
    return new SagaArchivo(
        id,
        tenantId,
        contenidoId,
        archivoId,
        EstadoSagaArchivo.ENLACE_EMITIDO,
        version,
        hash,
        mime,
        tamano,
        intentos,
        AHORA,
        EXPIRA,
        null,
        null,
        PLAZO,
        null,
        null,
        AHORA);
  }
}

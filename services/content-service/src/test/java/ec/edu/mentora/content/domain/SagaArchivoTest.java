package ec.edu.mentora.content.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Upload link, verdict deadline, retry and terminal state invariants of {@link SagaArchivo}. */
@SuppressFBWarnings(
    value = "RV_RETURN_VALUE_IGNORED",
    justification = "The calls are expected to throw before producing a value.")
@SuppressWarnings("NullAway")
class SagaArchivoTest {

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
  void emitidaStartsOnlyTheSignedLinkWithoutCountingAnAnalysisRequest() {
    SagaArchivo saga =
        SagaArchivo.emitida(
            ID,
            TENANT,
            CONTENIDO,
            ARCHIVO,
            HASH.toUpperCase(Locale.ROOT),
            " APPLICATION/PDF ",
            2048L,
            AHORA,
            EXPIRA,
            PLAZO);

    assertThat(saga.estado()).isEqualTo(EstadoSagaArchivo.ENLACE_EMITIDO);
    assertThat(saga.esperaVeredicto()).isTrue();
    assertThat(saga.version()).isZero();
    assertThat(saga.intentosAnalisis()).isZero();
    assertThat(saga.analisisSolicitadoEn()).isNull();
    assertThat(saga.enlaceUsadoEn()).isNull();
    assertThat(saga.resueltaEn()).isNull();
    assertThat(saga.motivoCierre()).isNull();
    assertThat(saga.hashSha256()).isEqualTo(HASH);
    assertThat(saga.tipoMime()).isEqualTo("application/pdf");
    assertThat(saga.creadaEn()).isEqualTo(AHORA);
    assertThat(saga.enlaceExpiraEn()).isEqualTo(EXPIRA);
    assertThat(saga.plazoVeredictoEn()).isEqualTo(PLAZO);
    assertThat(saga.enlaceVigenteEn(AHORA)).isTrue();
    assertThat(saga.enlaceVigenteEn(EXPIRA.minusMillis(1))).isTrue();
    assertThat(saga.enlaceVigenteEn(EXPIRA)).isFalse();
    assertThat(saga.enlaceVigenteEn(AHORA.minusMillis(1))).isFalse();
    assertThat(saga.vencidaEn(AHORA)).isFalse();
    assertThat(saga.vencidaEn(EXPIRA.minusMillis(1))).isFalse();
    assertThat(saga.vencidaEn(EXPIRA)).isTrue();
    assertThat(saga.puedeReintentar(3)).isFalse();
  }

  @Test
  void conSubidaStartsTheVerdictDeadlineAndCountsTheFirstAnalysisRequest() {
    Instant subida = AHORA.plusSeconds(60);
    Instant nuevoPlazo = subida.plusSeconds(600);

    SagaArchivo saga = emitida().conSubida(subida, nuevoPlazo);

    assertThat(saga.estado()).isEqualTo(EstadoSagaArchivo.EN_ANALISIS);
    assertThat(saga.version()).isEqualTo(1);
    assertThat(saga.intentosAnalisis()).isEqualTo(1);
    assertThat(saga.enlaceUsadoEn()).isEqualTo(subida);
    assertThat(saga.analisisSolicitadoEn()).isEqualTo(subida);
    assertThat(saga.plazoVeredictoEn()).isEqualTo(nuevoPlazo);
    assertThat(saga.actualizadoEn()).isEqualTo(subida);
    assertThat(saga.enlaceVigenteEn(subida)).isFalse();
    assertThat(saga.vencidaEn(nuevoPlazo.minusMillis(1))).isFalse();
    assertThat(saga.vencidaEn(nuevoPlazo)).isTrue();
    assertThat(saga.puedeReintentar(1)).isTrue();
    assertThat(saga.puedeReintentar(0)).isFalse();
  }

  @Test
  void conSubidaRejectsAUsedExpiredOrPrematureLinkAndABadDeadline() {
    SagaArchivo saga = emitida();
    Instant subida = AHORA.plusSeconds(60);

    assertThatThrownBy(() -> saga.conSubida(EXPIRA, PLAZO))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("not valid");
    assertThatThrownBy(() -> saga.conSubida(EXPIRA.plusMillis(1), PLAZO))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("not valid");
    assertThatThrownBy(() -> saga.conSubida(AHORA.minusMillis(1), PLAZO))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("not valid");
    assertThatThrownBy(() -> saga.conSubida(subida, subida))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("after the upload");
    assertThatThrownBy(() -> saga.conSubida(subida, null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("after the upload");

    SagaArchivo confirmada = saga.conSubida(subida, subida.plusSeconds(600));
    assertThatThrownBy(() -> confirmada.conSubida(subida.plusSeconds(1), PLAZO))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("already used");
    SagaArchivo cuarentenada = confirmada.resolverCuarentena(subida, "Infected");
    assertThatThrownBy(() -> cuarentenada.conSubida(subida, PLAZO))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("already reached a verdict");
  }

  @Test
  void reemitirReplacesAnUnusedLinkAndResetsTheAnalysisState() {
    Instant reemision = AHORA.plusSeconds(120);
    Instant nuevaExpiracion = reemision.plusSeconds(300);
    String otroHash = "f".repeat(64);

    SagaArchivo saga =
        emitida()
            .reemitirEnlace(
                reemision,
                nuevaExpiracion,
                reemision.plusSeconds(600),
                otroHash.toUpperCase(Locale.ROOT),
                "image/png",
                512L);

    assertThat(saga.estado()).isEqualTo(EstadoSagaArchivo.ENLACE_EMITIDO);
    assertThat(saga.version()).isEqualTo(1);
    assertThat(saga.hashSha256()).isEqualTo(otroHash);
    assertThat(saga.tipoMime()).isEqualTo("image/png");
    assertThat(saga.tamanoBytes()).isEqualTo(512L);
    assertThat(saga.intentosAnalisis()).isZero();
    assertThat(saga.analisisSolicitadoEn()).isNull();
    assertThat(saga.enlaceUsadoEn()).isNull();
    assertThat(saga.enlaceExpiraEn()).isEqualTo(nuevaExpiracion);
    assertThat(saga.actualizadoEn()).isEqualTo(reemision);
    assertThat(saga.enlaceVigenteEn(reemision)).isTrue();
  }

  @Test
  void reemitirRejectsInactiveSagasAndDeadlinesThatAreNotInTheFuture() {
    Instant reemision = AHORA.plusSeconds(120);
    SagaArchivo saga = emitida();

    assertThatThrownBy(
            () ->
                saga.reemitirEnlace(
                    reemision, reemision, reemision.plusSeconds(60), HASH, "image/png", 1L))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("future");
    assertThatThrownBy(
            () ->
                saga.reemitirEnlace(
                    reemision, reemision.plusSeconds(60), reemision, HASH, "image/png", 1L))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("future");

    SagaArchivo confirmada = saga.conSubida(reemision, reemision.plusSeconds(600));
    assertThatThrownBy(
            () ->
                confirmada.reemitirEnlace(
                    reemision.plusSeconds(1),
                    reemision.plusSeconds(300),
                    reemision.plusSeconds(900),
                    HASH,
                    "image/png",
                    1L))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("already used");
    SagaArchivo cuarentenada = confirmada.resolverCuarentena(reemision, "Infected");
    assertThatThrownBy(
            () ->
                cuarentenada.reemitirEnlace(
                    reemision.plusSeconds(1),
                    reemision.plusSeconds(300),
                    reemision.plusSeconds(900),
                    HASH,
                    "image/png",
                    1L))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("resolved");
  }

  @Test
  void conReintentoIncrementsTheAttemptAndMovesTheDeadline() {
    Instant subida = AHORA.plusSeconds(60);
    SagaArchivo confirmada = emitida().conSubida(subida, subida.plusSeconds(600));
    Instant reintento = subida.plusSeconds(600).plusSeconds(1);
    Instant nuevoPlazo = reintento.plusSeconds(600);

    SagaArchivo reintentada = confirmada.conReintento(reintento, nuevoPlazo);

    assertThat(reintentada.estado()).isEqualTo(EstadoSagaArchivo.EN_ANALISIS);
    assertThat(reintentada.version()).isEqualTo(2);
    assertThat(reintentada.intentosAnalisis()).isEqualTo(2);
    assertThat(reintentada.analisisSolicitadoEn()).isEqualTo(reintento);
    assertThat(reintentada.plazoVeredictoEn()).isEqualTo(nuevoPlazo);
    assertThat(reintentada.enlaceUsadoEn()).isEqualTo(subida);
    assertThat(reintentada.puedeReintentar(1)).isFalse();
    assertThat(reintentada.puedeReintentar(2)).isTrue();
    assertThat(reintentada.vencidaEn(reintento)).isFalse();
    assertThat(reintentada.vencidaEn(nuevoPlazo)).isTrue();

    assertThatThrownBy(() -> emitida().conReintento(reintento, nuevoPlazo))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("in progress");
    assertThatThrownBy(() -> confirmada.conReintento(reintento, reintento))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("future");
    assertThatThrownBy(() -> confirmada.conReintento(AHORA.minusSeconds(1), AHORA.plusSeconds(60)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("precede");
  }

  @Test
  void resolverLimpioPublishesOnceAndOnlyAfterConfirmation() {
    Instant subida = AHORA.plusSeconds(60);
    SagaArchivo confirmada = emitida().conSubida(subida, subida.plusSeconds(600));
    Instant veredicto = subida.plusSeconds(30);

    SagaArchivo publicada = confirmada.resolverLimpio(veredicto);

    assertThat(publicada.estado()).isEqualTo(EstadoSagaArchivo.PUBLICADO);
    assertThat(publicada.version()).isEqualTo(2);
    assertThat(publicada.resueltaEn()).isEqualTo(veredicto);
    assertThat(publicada.motivoCierre()).isNull();
    assertThat(publicada.esperaVeredicto()).isFalse();
    assertThat(publicada.resolverLimpio(veredicto.plusSeconds(5))).isSameAs(publicada);
    assertThat(publicada.resolverCuarentena(veredicto, "late").estado())
        .isEqualTo(EstadoSagaArchivo.EN_CUARENTENA);

    assertThatThrownBy(() -> confirmada.resolverLimpio(AHORA.minusSeconds(1)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("precede");
    assertThatThrownBy(() -> emitida().resolverLimpio(veredicto))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("confirmed upload");
    SagaArchivo cuarentenada = confirmada.resolverCuarentena(veredicto, "Infected");
    assertThatThrownBy(() -> cuarentenada.resolverLimpio(veredicto))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("quarantined");
  }

  @Test
  void resolverCuarentenaKeepsTheFirstReasonAndBlocksPublication() {
    Instant subida = AHORA.plusSeconds(60);
    SagaArchivo confirmada = emitida().conSubida(subida, subida.plusSeconds(600));
    Instant veredicto = subida.plusSeconds(30);

    SagaArchivo cuarentenada = confirmada.resolverCuarentena(veredicto, "Infected: EICAR");

    assertThat(cuarentenada.estado()).isEqualTo(EstadoSagaArchivo.EN_CUARENTENA);
    assertThat(cuarentenada.version()).isEqualTo(2);
    assertThat(cuarentenada.resueltaEn()).isEqualTo(veredicto);
    assertThat(cuarentenada.motivoCierre()).isEqualTo("Infected: EICAR");
    assertThat(cuarentenada.resolverCuarentena(veredicto.plusSeconds(5), "Other"))
        .isSameAs(cuarentenada);
    assertThatThrownBy(() -> cuarentenada.resolverLimpio(veredicto))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("quarantined");

    assertThatThrownBy(() -> confirmada.resolverCuarentena(veredicto, " "))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("1 to 500");
    assertThatThrownBy(() -> confirmada.resolverCuarentena(veredicto, "x".repeat(501)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("1 to 500");
    assertThatThrownBy(() -> confirmada.resolverCuarentena(AHORA.minusSeconds(1), "late"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("precede");

    SagaArchivo publicada = confirmada.resolverLimpio(veredicto);
    assertThat(publicada.resolverCuarentena(veredicto.plusSeconds(1), "Removed").estado())
        .isEqualTo(EstadoSagaArchivo.EN_CUARENTENA);
  }

  private static SagaArchivo emitida() {
    return SagaArchivo.emitida(
        ID, TENANT, CONTENIDO, ARCHIVO, HASH, "application/pdf", 2048L, AHORA, EXPIRA, PLAZO);
  }
}

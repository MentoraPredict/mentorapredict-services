package ec.edu.mentora.content.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.content.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.content.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.EstadoArchivo;
import ec.edu.mentora.content.domain.EstadoSagaArchivo;
import ec.edu.mentora.content.domain.ReferenciaArchivo;
import ec.edu.mentora.content.domain.SagaArchivo;
import ec.edu.mentora.content.domain.TipoContenido;
import ec.edu.mentora.platform.error.ConflictException;
import ec.edu.mentora.platform.error.NotFoundException;
import ec.edu.mentora.platform.error.ValidationException;
import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.testing.FixedClockProvider;
import ec.edu.mentora.testing.SequentialIdGenerator;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/** Signed upload link issuance: validation before signing, single-use reissue and persistence. */
@SuppressWarnings({"NullAway", "checkstyle:VisibilityModifier"})
class EnlaceSubidaServiceTest {

  private static final UUID TENANT = id(1);
  private static final UUID AULA = id(10);
  private static final UUID UNIDAD = id(20);
  private static final UUID DOCENTE = id(30);
  private static final UUID OTRO_DOCENTE = id(31);
  private static final UUID CONTENIDO = id(100);
  private static final UUID OTRO_CONTENIDO = id(101);
  private static final UUID CONTENIDO_TEXTO = id(102);
  private static final UUID ARCHIVO = id(200);
  private static final Instant AHORA = Instant.parse("2026-09-01T12:00:00Z");
  private static final String HASH = "a".repeat(64);
  private static final String OTRO_HASH = "b".repeat(64);

  private final ContenidoEnMemoria contenidos = new ContenidoEnMemoria();
  private final ArchivosEnMemoria archivos = new ArchivosEnMemoria();
  private final SagasArchivoEnMemoria sagas = new SagasArchivoEnMemoria();
  private final ProyeccionesEnMemoria proyecciones = new ProyeccionesEnMemoria();
  private final FirmadorEnlacesFalso firmador = new FirmadorEnlacesFalso();
  private final FixedClockProvider reloj = new FixedClockProvider(AHORA);
  private final SequentialIdGenerator ids = new SequentialIdGenerator();
  private final AccesoContenido acceso = new AccesoContenido(proyecciones, archivos);
  private final Actor docente = new Actor(DOCENTE, TENANT, Set.of(Rol.DOCENTE));
  private final EnlaceSubidaService servicio =
      new EnlaceSubidaService(
          contenidos,
          archivos,
          sagas,
          firmador,
          acceso,
          reloj,
          ids,
          Duration.ofMinutes(5),
          Duration.ofMinutes(10));

  @BeforeEach
  void preparar() {
    proyecciones.aulaConTitular(AULA, DOCENTE);
    contenidos.crear(archivo(CONTENIDO, ARCHIVO));
    contenidos.crear(archivo(OTRO_CONTENIDO, ARCHIVO));
    contenidos.crear(
        Contenido.nuevo(
            CONTENIDO_TEXTO,
            TENANT,
            AULA,
            UNIDAD,
            "Texto",
            null,
            TipoContenido.TEXTO,
            "Contenido",
            null,
            null,
            DOCENTE,
            AHORA.minusSeconds(60)));
  }

  @AfterEach
  void limpiar() {
    TenantContext.clear();
  }

  @Test
  void emitsASignedSingleUseLinkAndAPendingReferenceWithoutEmittingCommands() {
    ResultadoEnlaceSubida resultado =
        servicio.emitir(
            CONTENIDO,
            new EmitirEnlaceSubidaCommand(
                " APPLICATION/PDF ; charset=binary ", 2048L, HASH.toUpperCase(Locale.ROOT)),
            docente);

    SagaArchivo saga = resultado.saga();
    afirmaSagaEmitida(saga);
    assertThat(firmador.llamadas).isEqualTo(1);
    assertThat(firmador.ultimoArchivo).isEqualTo(ARCHIVO);
    assertThat(firmador.ultimoMime).isEqualTo("application/pdf");
    assertThat(firmador.ultimoTamano).isEqualTo(2048L);
    assertThat(firmador.ultimoAhora).isEqualTo(AHORA);
    assertThat(firmador.ultimaExpiracion).isEqualTo(AHORA.plusSeconds(300));
    assertThat(resultado.enlace().metodo()).isEqualTo("PUT");
    assertThat(resultado.enlace().expiraEn()).isEqualTo(AHORA.plusSeconds(300));
    assertThat(resultado.enlace().url())
        .startsWith("https://s3.local/mentora/")
        .contains(ARCHIVO.toString());
    assertThat(sagas.guardadas).containsOnlyKeys(saga.id());
    assertThat(sagas.buscar(saga.id()).orElseThrow()).isEqualTo(saga);
    ReferenciaArchivo referencia = archivos.buscar(ARCHIVO).orElseThrow();
    assertThat(referencia.estado()).isEqualTo(EstadoArchivo.PENDIENTE);
    assertThat(referencia.tipoMime()).isEqualTo("application/pdf");
    assertThat(referencia.tamanoBytes()).isEqualTo(2048L);
    assertThat(TenantContext.current()).isEmpty();
  }

  @Test
  void aDisallowedTypeIsRejectedBeforeSigningOrPersistingAnything() {
    assertThatThrownBy(
            () ->
                servicio.emitir(
                    CONTENIDO,
                    new EmitirEnlaceSubidaCommand("application/x-msdownload", 2048L, HASH),
                    docente))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("not allowed");
    assertNothingPersisted();
  }

  @Test
  void invalidSizeAndHashAreRejectedBeforeSigning() {
    assertThatThrownBy(() -> emitir("application/pdf", 0L, HASH))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("positive");
    assertThatThrownBy(
            () ->
                emitir(
                    "application/pdf",
                    ec.edu.mentora.content.domain.PoliticaArchivos.TAMANO_MAXIMO_BYTES + 1L,
                    HASH))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("maximum");
    assertThatThrownBy(() -> emitir("application/pdf", 10L, "not-a-hash"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("SHA-256");
    assertThatThrownBy(() -> emitir("application/pdf", 10L, null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("SHA-256");
    assertNothingPersisted();
  }

  @Test
  void nonFileContentMissingContentAndForeignTeacherAreRejectedBeforeSigning() {
    assertThatThrownBy(
            () ->
                servicio.emitir(
                    CONTENIDO_TEXTO,
                    new EmitirEnlaceSubidaCommand("application/pdf", 10L, HASH),
                    docente))
        .isInstanceOfSatisfying(
            ValidationException.class,
            error -> assertThat(error.code()).isEqualTo("CNT-ENLACE-TIPO"));
    assertThatThrownBy(
            () ->
                servicio.emitir(
                    id(999), new EmitirEnlaceSubidaCommand("application/pdf", 10L, HASH), docente))
        .isInstanceOfSatisfying(
            NotFoundException.class, error -> assertThat(error.code()).isEqualTo("CNT-404"));
    Actor ajeno = new Actor(OTRO_DOCENTE, TENANT, Set.of(Rol.DOCENTE));
    assertThatThrownBy(
            () ->
                servicio.emitir(
                    CONTENIDO, new EmitirEnlaceSubidaCommand("application/pdf", 10L, HASH), ajeno))
        .isInstanceOf(AccessDeniedException.class);
    assertNothingPersisted();
  }

  @Test
  void reissuingAnUnusedLinkReplacesItsParametersAndDeadlines() {
    SagaArchivo primera =
        servicio
            .emitir(
                CONTENIDO, new EmitirEnlaceSubidaCommand("application/pdf", 2048L, HASH), docente)
            .saga();
    reloj.set(AHORA.plusSeconds(60));

    SagaArchivo saga =
        servicio
            .emitir(
                CONTENIDO, new EmitirEnlaceSubidaCommand("image/png", 1024L, OTRO_HASH), docente)
            .saga();

    assertThat(saga.id()).isEqualTo(primera.id());
    assertThat(saga.version()).isEqualTo(1);
    assertThat(saga.estado()).isEqualTo(EstadoSagaArchivo.ENLACE_EMITIDO);
    assertThat(saga.tipoMime()).isEqualTo("image/png");
    assertThat(saga.tamanoBytes()).isEqualTo(1024L);
    assertThat(saga.hashSha256()).isEqualTo(OTRO_HASH);
    assertThat(saga.intentosAnalisis()).isZero();
    assertThat(saga.analisisSolicitadoEn()).isNull();
    assertThat(saga.enlaceExpiraEn()).isEqualTo(AHORA.plusSeconds(360));
    assertThat(sagas.guardadas).hasSize(1);
    assertThat(firmador.llamadas).isEqualTo(2);
    assertThat(archivos.buscar(ARCHIVO).orElseThrow().tipoMime()).isEqualTo("image/png");
  }

  @Test
  void aContentMismatchCannotIssueAnotherLink() {
    SagaArchivo emitida =
        servicio
            .emitir(
                CONTENIDO, new EmitirEnlaceSubidaCommand("application/pdf", 2048L, HASH), docente)
            .saga();
    sagas.guardar(emitida);

    assertThatThrownBy(
            () ->
                servicio.emitir(
                    OTRO_CONTENIDO,
                    new EmitirEnlaceSubidaCommand("application/pdf", 10L, HASH),
                    docente))
        .isInstanceOfSatisfying(
            ConflictException.class,
            error -> assertThat(error.code()).isEqualTo("CNT-ENLACE-CONTENIDO"));
  }

  @Test
  void aUsedOrQuarantinedSagaCannotIssueAnotherLink() {
    SagaArchivo emitida = emitidaDeServicio();
    SagaArchivo confirmada = emitida.conSubida(AHORA.plusSeconds(30), AHORA.plusSeconds(630));
    sagas.guardar(confirmada);
    assertThatThrownBy(() -> emitir("application/pdf", 10L, HASH))
        .isInstanceOfSatisfying(
            ConflictException.class,
            error -> assertThat(error.code()).isEqualTo("CNT-ENLACE-USADO"));

    sagas.guardar(confirmada.resolverCuarentena(AHORA.plusSeconds(40), "Infected"));
    assertThatThrownBy(() -> emitir("application/pdf", 10L, HASH))
        .isInstanceOf(ArchivoEnCuarentenaException.class);

    sagas.guardadas.clear();
    sagas.guardar(emitida.resolverCuarentena(AHORA.plusSeconds(1), "Infected"));
    assertThatThrownBy(() -> emitir("application/pdf", 10L, HASH))
        .isInstanceOf(ArchivoEnCuarentenaException.class);
  }

  @Test
  void aPublishedSagaCannotIssueAnotherLink() {
    sagas.guardar(
        emitidaDeServicio()
            .conSubida(AHORA.plusSeconds(30), AHORA.plusSeconds(630))
            .resolverLimpio(AHORA.plusSeconds(40)));
    assertThatThrownBy(() -> emitir("application/pdf", 10L, HASH))
        .isInstanceOfSatisfying(
            ConflictException.class,
            error -> assertThat(error.code()).isEqualTo("CNT-ENLACE-RESUELTA"));
  }

  @Test
  void aBlockedOrAlreadyReleasedReferenceWithoutSagaRejectsTheLink() {
    archivos.conEstado(TENANT, ARCHIVO, EstadoArchivo.DISPONIBLE, AHORA);
    assertThatThrownBy(() -> emitir("application/pdf", 10L, HASH))
        .isInstanceOfSatisfying(
            ConflictException.class,
            error -> assertThat(error.code()).isEqualTo("CNT-ENLACE-ARCHIVO"));
    archivos.conEstado(TENANT, ARCHIVO, EstadoArchivo.CUARENTENA, AHORA);
    assertThatThrownBy(() -> emitir("application/pdf", 10L, HASH))
        .isInstanceOf(ArchivoEnCuarentenaException.class);
    assertThat(firmador.llamadas).isZero();
    assertThat(sagas.guardadas).isEmpty();
  }

  private SagaArchivo emitidaDeServicio() {
    return servicio
        .emitir(CONTENIDO, new EmitirEnlaceSubidaCommand("application/pdf", 2048L, HASH), docente)
        .saga();
  }

  private ResultadoEnlaceSubida emitir(String mime, long tamano, String hash) {
    return servicio.emitir(CONTENIDO, new EmitirEnlaceSubidaCommand(mime, tamano, hash), docente);
  }

  private void assertNothingPersisted() {
    assertThat(firmador.llamadas).isZero();
    assertThat(sagas.guardadas).isEmpty();
    assertThat(archivos.buscar(ARCHIVO)).isEmpty();
  }

  private static void afirmaSagaEmitida(SagaArchivo saga) {
    assertThat(saga.estado()).isEqualTo(EstadoSagaArchivo.ENLACE_EMITIDO);
    assertThat(saga.tenantId()).isEqualTo(TENANT);
    assertThat(saga.contenidoId()).isEqualTo(CONTENIDO);
    assertThat(saga.archivoId()).isEqualTo(ARCHIVO);
    assertThat(saga.version()).isZero();
    assertThat(saga.intentosAnalisis()).isZero();
    assertThat(saga.analisisSolicitadoEn()).isNull();
    assertThat(saga.enlaceUsadoEn()).isNull();
    assertThat(saga.tipoMime()).isEqualTo("application/pdf");
    assertThat(saga.tamanoBytes()).isEqualTo(2048L);
    assertThat(saga.hashSha256()).isEqualTo(HASH);
    assertThat(saga.creadaEn()).isEqualTo(AHORA);
    assertThat(saga.enlaceExpiraEn()).isEqualTo(AHORA.plusSeconds(300));
    assertThat(saga.plazoVeredictoEn()).isEqualTo(AHORA.plusSeconds(600));
  }

  private static Contenido archivo(UUID contenidoId, UUID archivoId) {
    return Contenido.nuevo(
        contenidoId,
        TENANT,
        AULA,
        UNIDAD,
        "Material",
        null,
        TipoContenido.ARCHIVO,
        null,
        null,
        archivoId,
        DOCENTE,
        AHORA.minusSeconds(60));
  }

  private static UUID id(int suffix) {
    return UUID.fromString("0190f2b4-0000-7000-8000-%012d".formatted(suffix));
  }
}

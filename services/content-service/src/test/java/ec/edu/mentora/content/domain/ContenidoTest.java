package ec.edu.mentora.content.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/** Invariants, working-copy edits and lifecycle of the content aggregate. */
@SuppressWarnings("NullAway")
class ContenidoTest {

  private static final UUID ID = UUID.fromString("0190f2b4-0000-7000-8000-0000000000c1");
  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID UNIDAD = UUID.fromString("0190f2b4-0000-7000-8000-0000000000b1");
  private static final UUID AUTOR = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final UUID ARCHIVO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000f1");
  private static final Instant ANTES = Instant.parse("2026-09-01T12:00:00Z");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:05:00Z");

  @Test
  void aNewTextContentStartsAsADraftWithoutPublishedVersions() {
    Contenido contenido = texto("Contenido de la unidad");

    assertThat(contenido.estado()).isEqualTo(EstadoContenido.BORRADOR);
    assertThat(contenido.version()).isZero();
    assertThat(contenido.ultimaVersion()).isZero();
    assertThat(contenido.creadoEn()).isEqualTo(ANTES);
    assertThat(contenido.actualizadoEn()).isEqualTo(ANTES);
    assertThat(contenido.contenidoTexto()).isEqualTo("Contenido de la unidad");
    assertThat(contenido.url()).isNull();
    assertThat(contenido.archivoId()).isNull();
  }

  @Test
  void aNewLinkContentKeepsItsAbsoluteUrl() {
    Contenido enlace = enlace("https://mentora.example/recursos/guia");

    assertThat(enlace.tipo()).isEqualTo(TipoContenido.ENLACE);
    assertThat(enlace.url()).isEqualTo("https://mentora.example/recursos/guia");
    assertThat(enlace.contenidoTexto()).isNull();
  }

  @Test
  void aNewFileContentOnlyKeepsTheOpaqueFileIdentifier() {
    Contenido archivo = archivo(ARCHIVO);

    assertThat(archivo.tipo()).isEqualTo(TipoContenido.ARCHIVO);
    assertThat(archivo.archivoId()).isEqualTo(ARCHIVO);
    assertThat(archivo.contenidoTexto()).isNull();
    assertThat(archivo.url()).isNull();
  }

  @Test
  void rejectsMissingIdentityOrTimestamps() {
    assertThatThrownBy(() -> conValores(null, "Titulo", null, 0, 0))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("identity");
    assertThatThrownBy(() -> conValores(ID, "Titulo", null, -1, 0))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("negative");
    assertThatThrownBy(() -> conValores(ID, "Titulo", null, 0, -1))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("negative");
  }

  @Test
  void rejectsTitlesAndDescriptionsOutsideTheirBounds() {
    assertThatThrownBy(() -> conValores(ID, "   ", "Descripcion breve", 0, 0))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("titulo");
    assertThatThrownBy(() -> conValores(ID, "x".repeat(201), "Descripcion breve", 0, 0))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("titulo");

    Contenido conDescripcion = conValores(ID, "Titulo", "d".repeat(2000), 0, 0);
    assertThat(conDescripcion.descripcion()).hasSize(2000);
    assertThatThrownBy(() -> conValores(ID, "Titulo", "d".repeat(2001), 0, 0))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("descripcion");
  }

  @Test
  void aTextContentCannotCarryALinkAFileOrBlankBody() {
    assertThatThrownBy(() -> construir(TipoContenido.TEXTO, null, "https://x.example", null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("text");
    assertThatThrownBy(() -> construir(TipoContenido.TEXTO, "texto", null, ARCHIVO))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("text");
    assertThatThrownBy(() -> construir(TipoContenido.TEXTO, " ", null, null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("contenidoTexto");
    assertThatThrownBy(() -> construir(TipoContenido.TEXTO, "x".repeat(20_001), null, null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("contenidoTexto");
  }

  @Test
  void aLinkContentRequiresAnAbsoluteHttpUrlAndNothingElse() {
    assertThatThrownBy(() -> construir(TipoContenido.ENLACE, "texto", "https://x.example", null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("link");
    assertThatThrownBy(() -> construir(TipoContenido.ENLACE, null, null, null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("url");
    assertThatThrownBy(() -> construir(TipoContenido.ENLACE, null, "ftp://x.example", null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("http");
    assertThatThrownBy(() -> construir(TipoContenido.ENLACE, null, "not a url", null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("URL");
    assertThatThrownBy(() -> construir(TipoContenido.ENLACE, null, "https://x.example", ARCHIVO))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("link");
  }

  @Test
  void aFileContentRequiresAFileIdentifierAndNothingElse() {
    assertThatThrownBy(() -> construir(TipoContenido.ARCHIVO, "texto", null, ARCHIVO))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("file");
    assertThatThrownBy(() -> construir(TipoContenido.ARCHIVO, null, "https://x.example", ARCHIVO))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("file");
    assertThatThrownBy(() -> construir(TipoContenido.ARCHIVO, null, null, null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("archivoId");
  }

  @Test
  void editingTheWorkingCopyOnlyChangesWhatWasSent() {
    Contenido original = texto("Contenido original");
    Contenido editado =
        original.conCambios(
            "Titulo nuevo", "Descripcion nueva", "Contenido nuevo", null, null, AHORA);

    assertThat(editado.titulo()).isEqualTo("Titulo nuevo");
    assertThat(editado.descripcion()).isEqualTo("Descripcion nueva");
    assertThat(editado.contenidoTexto()).isEqualTo("Contenido nuevo");
    assertThat(editado.version()).isEqualTo(1);
    assertThat(editado.ultimaVersion()).isZero();
    assertThat(editado.creadoEn()).isEqualTo(ANTES);
    assertThat(editado.actualizadoEn()).isEqualTo(AHORA);
    assertThat(original.titulo()).isEqualTo("Guia de estudio");

    Contenido sinCambios = original.conCambios(null, null, null, null, null, AHORA);
    assertThat(sinCambios.titulo()).isEqualTo(original.titulo());
    assertThat(sinCambios.contenidoTexto()).isEqualTo(original.contenidoTexto());
  }

  @Test
  void editingIgnoresFieldsThatBelongToAnotherType() {
    Contenido enlace = enlace("https://mentora.example/a");
    Contenido editado =
        enlace.conCambios(
            null, null, "texto ignorado", "https://mentora.example/b", ARCHIVO, AHORA);

    assertThat(editado.contenidoTexto()).isNull();
    assertThat(editado.url()).isEqualTo("https://mentora.example/b");
    assertThat(editado.archivoId()).isNull();

    Contenido archivo = archivo(ARCHIVO);
    UUID otroArchivo = UUID.fromString("0190f2b4-0000-7000-8000-0000000000f2");
    Contenido cambiado =
        archivo.conCambios(null, null, "texto", "https://x.example", otroArchivo, AHORA);
    assertThat(cambiado.archivoId()).isEqualTo(otroArchivo);
    assertThat(cambiado.contenidoTexto()).isNull();
    assertThat(cambiado.url()).isNull();
  }

  @Test
  void sendingARevisionMovesDraftOrPublishedIntoSingleQuarantine() {
    Contenido borrador = texto("Contenido");
    Contenido revision = borrador.enviarARevision(AHORA);
    assertThat(revision.estado()).isEqualTo(EstadoContenido.EN_CUARENTENA);
    assertThat(revision.version()).isEqualTo(1);

    Contenido repetido = revision.enviarARevision(AHORA);
    assertThat(repetido).isSameAs(revision);

    Contenido publicado = revision.publicar(1, AHORA);
    assertThat(publicado.estado()).isEqualTo(EstadoContenido.PUBLICADO);
    assertThat(publicado.ultimaVersion()).isEqualTo(1);
    assertThat(publicado.enviarARevision(AHORA).estado()).isEqualTo(EstadoContenido.EN_CUARENTENA);
  }

  @Test
  void publishingRequiresReviewStateAndTheNextSequentialNumber() {
    Contenido borrador = texto("Contenido");
    assertThatThrownBy(() -> publicarFallando(borrador, 1, AHORA))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("review");

    Contenido revision = borrador.enviarARevision(AHORA);
    assertThatThrownBy(() -> publicarFallando(revision, 2, AHORA))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("sequential");

    Contenido publicado = revision.publicar(1, AHORA);
    assertThat(publicado.version()).isEqualTo(2);
    assertThat(publicado.ultimaVersion()).isEqualTo(1);
    assertThat(publicado.estado()).isEqualTo(EstadoContenido.PUBLICADO);
  }

  @SuppressFBWarnings(
      value = "RV_RETURN_VALUE_IGNORED",
      justification = "The call is expected to throw before producing a value.")
  private static void publicarFallando(Contenido contenido, int numero, Instant momento) {
    contenido.publicar(numero, momento);
  }

  @Test
  void quarantineMovesEveryStateIntoReviewOnlyOnce() {
    Contenido borrador = texto("Contenido");
    Contenido enCuarentena = borrador.enCuarentena(AHORA);
    assertThat(enCuarentena.estado()).isEqualTo(EstadoContenido.EN_CUARENTENA);
    assertThat(enCuarentena.version()).isEqualTo(1);
    assertThat(enCuarentena.enCuarentena(AHORA)).isSameAs(enCuarentena);

    Contenido publicado = enCuarentena.publicar(1, AHORA);
    assertThat(publicado.enCuarentena(AHORA).estado()).isEqualTo(EstadoContenido.EN_CUARENTENA);
  }

  @Test
  void nonOwnersOnlySeePublishedContentWhoseFileIsReleased() {
    Contenido publicado = texto("Contenido").enviarARevision(AHORA).publicar(1, AHORA);
    assertThat(publicado.visibleParaNoGestor(null)).isTrue();

    Contenido borrador = texto("Contenido");
    assertThat(borrador.visibleParaNoGestor(null)).isFalse();
    assertThat(borrador.enviarARevision(AHORA).visibleParaNoGestor(null)).isFalse();

    Contenido archivoPublicado = archivo(ARCHIVO).enviarARevision(AHORA).publicar(1, AHORA);
    assertThat(archivoPublicado.visibleParaNoGestor(EstadoArchivo.DISPONIBLE)).isTrue();
    assertThat(archivoPublicado.visibleParaNoGestor(null)).isFalse();
    assertThat(archivoPublicado.visibleParaNoGestor(EstadoArchivo.PENDIENTE)).isFalse();
    assertThat(archivoPublicado.visibleParaNoGestor(EstadoArchivo.CUARENTENA)).isFalse();
    assertThat(archivoPublicado.visibleParaNoGestor(EstadoArchivo.RECHAZADO)).isFalse();
    assertThat(archivoPublicado.visibleParaNoGestor(EstadoArchivo.ELIMINADO)).isFalse();
  }

  private static Contenido texto(String cuerpo) {
    return Contenido.nuevo(
        ID,
        TENANT,
        AULA,
        UNIDAD,
        "Guia de estudio",
        "Descripcion breve",
        TipoContenido.TEXTO,
        cuerpo,
        null,
        null,
        AUTOR,
        ANTES);
  }

  private static Contenido conValores(
      @Nullable UUID id,
      String titulo,
      @Nullable String descripcion,
      int version,
      int ultimaVersion) {
    return new Contenido(
        id,
        TENANT,
        AULA,
        UNIDAD,
        titulo,
        descripcion,
        TipoContenido.TEXTO,
        "Contenido",
        null,
        null,
        EstadoContenido.BORRADOR,
        version,
        ultimaVersion,
        AUTOR,
        ANTES,
        ANTES);
  }

  private static Contenido enlace(String url) {
    return Contenido.nuevo(
        ID,
        TENANT,
        AULA,
        UNIDAD,
        "Enlace externo",
        null,
        TipoContenido.ENLACE,
        null,
        url,
        null,
        AUTOR,
        ANTES);
  }

  private static Contenido archivo(UUID archivoId) {
    return Contenido.nuevo(
        ID,
        TENANT,
        AULA,
        UNIDAD,
        "Material adjunto",
        null,
        TipoContenido.ARCHIVO,
        null,
        null,
        archivoId,
        AUTOR,
        ANTES);
  }

  private static Contenido construir(
      TipoContenido tipo, @Nullable String texto, @Nullable String url, @Nullable UUID archivoId) {
    return new Contenido(
        ID,
        TENANT,
        AULA,
        UNIDAD,
        "Titulo",
        null,
        tipo,
        texto,
        url,
        archivoId,
        EstadoContenido.BORRADOR,
        0,
        0,
        AUTOR,
        ANTES,
        ANTES);
  }
}

package ec.edu.mentora.content.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Deterministic fingerprint, immutable versions and projection invariants. */
@SuppressWarnings("NullAway")
class ModelosDeContenidoTest {

  private static final UUID ID = UUID.fromString("0190f2b4-0000-7000-8000-0000000000c1");
  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID CONTENIDO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000d1");
  private static final UUID ARCHIVO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000f1");
  private static final UUID AUTOR = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final Instant ANTES = Instant.parse("2026-09-01T12:00:00Z");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:05:00Z");

  @Test
  void theFingerprintIsDeterministicAndSensitiveToEveryField() {
    String base = HuellaContenido.calcular(ARCHIVO, TipoContenido.ARCHIVO, null, "d", "t", null);
    String same = HuellaContenido.calcular(ARCHIVO, TipoContenido.ARCHIVO, null, "d", "t", null);

    assertThat(base).isEqualTo(same).hasSize(64).matches("[0-9a-f]{64}");
    assertThat(HuellaContenido.calcular(null, TipoContenido.TEXTO, "x", null, "t", null))
        .isNotEqualTo(HuellaContenido.calcular(null, TipoContenido.TEXTO, "y", null, "t", null));
    assertThat(HuellaContenido.calcular(null, TipoContenido.TEXTO, "x", null, "t", null))
        .isNotEqualTo(
            HuellaContenido.calcular(
                null, TipoContenido.TEXTO, "x", "d", "t", "https://x.example"));
  }

  @Test
  void aVersionSnapshotsTheContentAndItsHash() {
    Contenido contenido = contenido();

    VersionContenido version = VersionContenido.desde(ID, contenido, 1, AUTOR, AHORA);

    assertThat(version.id()).isEqualTo(ID);
    assertThat(version.contenidoId()).isEqualTo(contenido.id());
    assertThat(version.numero()).isEqualTo(1);
    assertThat(version.titulo()).isEqualTo(contenido.titulo());
    assertThat(version.descripcion()).isEqualTo(contenido.descripcion());
    assertThat(version.tipo()).isEqualTo(contenido.tipo());
    assertThat(version.contenidoTexto()).isEqualTo(contenido.contenidoTexto());
    assertThat(version.publicadoPor()).isEqualTo(AUTOR);
    assertThat(version.publicadoEn()).isEqualTo(AHORA);
    assertThat(version.hashContenido())
        .isEqualTo(
            HuellaContenido.calcular(
                contenido.archivoId(),
                contenido.tipo(),
                contenido.contenidoTexto(),
                contenido.descripcion(),
                contenido.titulo(),
                contenido.url()));
  }

  @Test
  void aVersionRejectsIncompleteIdentityAndInvalidNumbers() {
    assertThatThrownBy(() -> version(ID, 0, "hash"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("starts at one");
    assertThatThrownBy(() -> version(ID, 1, " "))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("identity");
    assertThatThrownBy(() -> version(null, 1, "hash"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("identity");
  }

  private static VersionContenido version(UUID id, int numero, String hash) {
    return new VersionContenido(
        id,
        TENANT,
        CONTENIDO,
        numero,
        "t",
        null,
        TipoContenido.TEXTO,
        "x",
        null,
        null,
        AUTOR,
        AHORA,
        hash);
  }

  @Test
  void aFileReferenceKeepsOnlyItsRevisionStateAndMetadata() {
    ReferenciaArchivo pendiente = ReferenciaArchivo.pendiente(TENANT, ARCHIVO, ANTES);
    assertThat(pendiente.estado()).isEqualTo(EstadoArchivo.PENDIENTE);
    assertThat(pendiente.tipoMime()).isNull();
    assertThat(pendiente.tamanoBytes()).isNull();

    ReferenciaArchivo disponible =
        pendiente.conEstado(EstadoArchivo.DISPONIBLE, "application/pdf", 1024L, AHORA);
    assertThat(disponible.estado()).isEqualTo(EstadoArchivo.DISPONIBLE);
    assertThat(disponible.tipoMime()).isEqualTo("application/pdf");
    assertThat(disponible.tamanoBytes()).isEqualTo(1024L);
    assertThat(disponible.actualizadoEn()).isEqualTo(AHORA);

    assertThatThrownBy(
            () ->
                new ReferenciaArchivo(TENANT, ARCHIVO, EstadoArchivo.DISPONIBLE, null, -1L, AHORA))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("negative");
    assertThatThrownBy(
            () -> new ReferenciaArchivo(TENANT, null, EstadoArchivo.DISPONIBLE, null, null, AHORA))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("requires");
  }

  @Test
  void theFileStateOnlyReleasesCleanFilesAndBlocksBadOnes() {
    assertThat(EstadoArchivo.DISPONIBLE.liberado()).isTrue();
    assertThat(EstadoArchivo.PENDIENTE.liberado()).isFalse();
    assertThat(EstadoArchivo.CUARENTENA.liberado()).isFalse();
    assertThat(EstadoArchivo.RECHAZADO.liberado()).isFalse();
    assertThat(EstadoArchivo.ELIMINADO.liberado()).isFalse();

    assertThat(EstadoArchivo.CUARENTENA.bloqueaPublicacion()).isTrue();
    assertThat(EstadoArchivo.RECHAZADO.bloqueaPublicacion()).isTrue();
    assertThat(EstadoArchivo.ELIMINADO.bloqueaPublicacion()).isTrue();
    assertThat(EstadoArchivo.DISPONIBLE.bloqueaPublicacion()).isFalse();
    assertThat(EstadoArchivo.PENDIENTE.bloqueaPublicacion()).isFalse();
  }

  @Test
  void aQuarantineRecordNeedsAContentAFileAndAReason() {
    Cuarentena cuarentena =
        new Cuarentena(ID, TENANT, CONTENIDO, ARCHIVO, "Antivirus rejected the file", ID, AHORA);
    assertThat(cuarentena.id()).isEqualTo(ID);
    assertThat(cuarentena.origenEventoId()).isEqualTo(ID);

    assertThatThrownBy(() -> new Cuarentena(ID, TENANT, CONTENIDO, ARCHIVO, "  ", null, AHORA))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("requires");
    assertThatThrownBy(
            () -> new Cuarentena(ID, TENANT, CONTENIDO, ARCHIVO, "x".repeat(501), null, AHORA))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("too long");
  }

  @Test
  void theClassroomProjectionKnowsItsTitularTeacher() {
    AulaProyectada aula = new AulaProyectada(CONTENIDO, AUTOR, "Matematicas", "ACTIVA");
    assertThat(aula.esTitular(AUTOR)).isTrue();
    assertThat(aula.estaCerrada()).isFalse();
    assertThat(aula.esTitular(UUID.fromString("0190f2b4-0000-7000-8000-0000000000e9"))).isFalse();
    assertThat(new AulaProyectada(CONTENIDO, AUTOR, "Matematicas", "ARCHIVADA").estaCerrada())
        .isTrue();
    assertThatThrownBy(() -> new AulaProyectada(null, AUTOR, "Matematicas", "ACTIVA"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void theUnitProjectionRequiresItsClassroomAndPublicationTime() {
    UnidadProyectada unidad = new UnidadProyectada(ID, CONTENIDO, "Unidad 1", 1, AHORA);
    assertThat(unidad.aulaId()).isEqualTo(CONTENIDO);
    assertThat(unidad.publicadaEn()).isEqualTo(AHORA);
    assertThatThrownBy(() -> new UnidadProyectada(ID, CONTENIDO, "Unidad 1", 1, null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void theLifecycleEnumsExposeEveryStableName() {
    assertThat(EstadoContenido.values())
        .containsExactly(
            EstadoContenido.BORRADOR, EstadoContenido.EN_CUARENTENA, EstadoContenido.PUBLICADO);
    assertThat(TipoContenido.values())
        .containsExactly(TipoContenido.TEXTO, TipoContenido.ENLACE, TipoContenido.ARCHIVO);
    assertThat(EstadoCuarentena.values())
        .containsExactly(EstadoCuarentena.ACTIVA, EstadoCuarentena.RESUELTA);
  }

  private static Contenido contenido() {
    return Contenido.nuevo(
        CONTENIDO,
        TENANT,
        UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1"),
        UUID.fromString("0190f2b4-0000-7000-8000-0000000000b1"),
        "Guia de estudio",
        "Descripcion breve",
        TipoContenido.TEXTO,
        "Contenido de la guia",
        null,
        null,
        AUTOR,
        ANTES);
  }
}

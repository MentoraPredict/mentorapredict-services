package ec.edu.mentora.content.domain;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Immutable snapshot of a published content version.
 *
 * <p>Rows are only inserted; the repository never updates or deletes them. Each version has a
 * sequential number per content and a deterministic hash of its snapshot.
 */
@SuppressWarnings("checkstyle:ParameterNumber")
public record VersionContenido(
    UUID id,
    UUID tenantId,
    UUID contenidoId,
    int numero,
    String titulo,
    @Nullable String descripcion,
    TipoContenido tipo,
    @Nullable String contenidoTexto,
    @Nullable String url,
    @Nullable UUID archivoId,
    UUID publicadoPor,
    Instant publicadoEn,
    String hashContenido) {

  public VersionContenido {
    exigirIdentidad(id, tenantId, contenidoId, titulo, tipo, publicadoPor, publicadoEn);
    if (hashContenido == null || hashContenido.isBlank()) {
      throw new IllegalArgumentException("A content version requires all identity fields");
    }
    if (numero < 1) {
      throw new IllegalArgumentException("The version number starts at one");
    }
  }

  @SuppressWarnings("checkstyle:ParameterNumber")
  private static void exigirIdentidad(
      UUID id,
      UUID tenantId,
      UUID contenidoId,
      String titulo,
      TipoContenido tipo,
      UUID publicadoPor,
      Instant publicadoEn) {
    if (id == null
        || tenantId == null
        || contenidoId == null
        || titulo == null
        || tipo == null
        || publicadoPor == null
        || publicadoEn == null) {
      throw new IllegalArgumentException("A content version requires all identity fields");
    }
  }

  /** Snapshots the current working copy of a content as the next immutable version. */
  public static VersionContenido desde(
      UUID id, Contenido contenido, int numero, UUID publicadoPor, Instant publicadoEn) {
    String hash =
        HuellaContenido.calcular(
            contenido.archivoId(),
            contenido.tipo(),
            contenido.contenidoTexto(),
            contenido.descripcion(),
            contenido.titulo(),
            contenido.url());
    return new VersionContenido(
        id,
        contenido.tenantId(),
        contenido.id(),
        numero,
        contenido.titulo(),
        contenido.descripcion(),
        contenido.tipo(),
        contenido.contenidoTexto(),
        contenido.url(),
        contenido.archivoId(),
        publicadoPor,
        publicadoEn,
        hash);
  }
}

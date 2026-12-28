package ec.edu.mentora.content.domain;

import java.util.Locale;
import java.util.Set;

/** Allowed file types and size limits for signed uploads of classroom content. */
public final class PoliticaArchivos {

  /** Maximum declared size of a content file: 25 MiB. */
  public static final long TAMANO_MAXIMO_BYTES = 25L * 1024L * 1024L;

  private static final Set<String> TIPOS_PERMITIDOS =
      Set.of(
          "application/pdf",
          "image/png",
          "image/jpeg",
          "image/webp",
          "image/gif",
          "text/plain",
          "text/csv",
          "application/msword",
          "application/vnd.ms-excel",
          "application/vnd.ms-powerpoint",
          "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
          "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
          "application/vnd.openxmlformats-officedocument.presentationml.presentation");

  private PoliticaArchivos() {}

  /** Validates and normalizes an allowed MIME type, rejecting anything outside the allow list. */
  public static String validarTipoMime(String tipoMime) {
    String normalizado = normalizar(tipoMime);
    if (!TIPOS_PERMITIDOS.contains(normalizado)) {
      throw new IllegalArgumentException("The file type is not allowed for upload: " + tipoMime);
    }
    return normalizado;
  }

  /** Normalizes a MIME type without validating it against the allow list. */
  public static String normalizar(String tipoMime) {
    if (tipoMime == null) {
      throw new IllegalArgumentException("The file type is required");
    }
    String base = tipoMime.trim().toLowerCase(Locale.ROOT);
    int parametros = base.indexOf(';');
    if (parametros >= 0) {
      base = base.substring(0, parametros).trim();
    }
    if (base.isEmpty() || base.length() > 200) {
      throw new IllegalArgumentException("The file type must have 1 to 200 characters");
    }
    return base;
  }

  /** Validates that the declared size is positive and within the allowed maximum. */
  public static long validarTamano(long tamanoBytes) {
    if (tamanoBytes <= 0) {
      throw new IllegalArgumentException("The file size must be positive");
    }
    if (tamanoBytes > TAMANO_MAXIMO_BYTES) {
      throw new IllegalArgumentException(
          "The file exceeds the maximum allowed size of " + TAMANO_MAXIMO_BYTES + " bytes");
    }
    return tamanoBytes;
  }
}

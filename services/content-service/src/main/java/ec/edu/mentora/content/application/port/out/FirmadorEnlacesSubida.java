package ec.edu.mentora.content.application.port.out;

import java.time.Instant;
import java.util.UUID;

/** Output port that signs single-use PUT links for the direct upload of a content file. */
@SuppressWarnings("checkstyle:ParameterNumber")
public interface FirmadorEnlacesSubida {

  /**
   * Signs a PUT link for the expected object. The object key is derived server-side and never
   * stored by CNT; the link only allows putting the expected type and size once.
   */
  EnlaceFirmado firmarPut(
      UUID tenantId,
      UUID contenidoId,
      UUID archivoId,
      String tipoMime,
      long tamanoBytes,
      Instant ahora,
      Instant expiraEn);

  /** Signed URL and its expiration. */
  record EnlaceFirmado(String url, Instant expiraEn, String metodo) {

    public EnlaceFirmado {
      if (url == null || url.isBlank() || expiraEn == null || metodo == null || metodo.isBlank()) {
        throw new IllegalArgumentException("A signed upload link requires url, method and expiry");
      }
    }
  }
}

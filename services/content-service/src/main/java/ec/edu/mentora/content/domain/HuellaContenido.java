package ec.edu.mentora.content.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Deterministic SHA-256 fingerprint of an immutable content version snapshot. */
public final class HuellaContenido {

  private HuellaContenido() {}

  /** Computes the version hash without depending on the clock, the environment or random state. */
  @SuppressWarnings("checkstyle:ParameterNumber")
  public static String calcular(
      @Nullable UUID archivoId,
      TipoContenido tipo,
      @Nullable String contenidoTexto,
      @Nullable String descripcion,
      String titulo,
      @Nullable String url) {
    String material =
        String.join(
            "\u001f",
            tipo.name(),
            titulo,
            descripcion == null ? "" : descripcion,
            contenidoTexto == null ? "" : contenidoTexto,
            url == null ? "" : url,
            archivoId == null ? "" : archivoId.toString());
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(material.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 is not available in this runtime", exception);
    }
  }
}

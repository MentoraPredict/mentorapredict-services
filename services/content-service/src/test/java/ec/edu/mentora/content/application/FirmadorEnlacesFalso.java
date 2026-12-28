package ec.edu.mentora.content.application;

import ec.edu.mentora.content.application.port.out.FirmadorEnlacesSubida;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** In-memory signer that records the parameters of the last signed link. */
@SuppressWarnings({"checkstyle:VisibilityModifier", "checkstyle:ParameterNumber"})
final class FirmadorEnlacesFalso implements FirmadorEnlacesSubida {

  int llamadas;
  @Nullable UUID ultimoArchivo;
  @Nullable String ultimoMime;
  long ultimoTamano;
  @Nullable Instant ultimoAhora;
  @Nullable Instant ultimaExpiracion;

  @Override
  public EnlaceFirmado firmarPut(
      UUID tenantId,
      UUID contenidoId,
      UUID archivoId,
      String tipoMime,
      long tamanoBytes,
      Instant ahora,
      Instant expiraEn) {
    llamadas++;
    ultimoArchivo = archivoId;
    ultimoMime = tipoMime;
    ultimoTamano = tamanoBytes;
    ultimoAhora = ahora;
    ultimaExpiracion = expiraEn;
    return new EnlaceFirmado(
        "https://s3.local/mentora/instituciones/" + tenantId + "/archivos/" + archivoId,
        expiraEn,
        "PUT");
  }
}

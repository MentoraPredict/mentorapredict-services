package ec.edu.mentora.aca.infrastructure.grpc;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Integrity-protected cursor format; keys are provisioned externally. */
final class CursoresHmacAcademicos implements CursoresAcademicosGrpc {
  private static final int MAX_TOKEN = 1024;
  private final SecretKeySpec clave;

  CursoresHmacAcademicos(byte[] clave) {
    if (clave.length < 32 || todosIguales(clave)) {
      throw new IllegalArgumentException("Cursor key must contain at least 32 bytes");
    }
    this.clave = new SecretKeySpec(clave.clone(), "HmacSHA256");
  }

  private static boolean todosIguales(byte[] clave) {
    for (int i = 1; i < clave.length; i++) {
      if (clave[i] != clave[0]) {
        return false;
      }
    }
    return true;
  }

  @Override
  public String emitir(UUID tenant, String consulta, Optional<UUID> filtro, UUID ultimo) {
    String contenido = contenido(tenant, consulta, filtro, ultimo);
    byte[] bytes = contenido.getBytes(StandardCharsets.UTF_8);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        + "."
        + Base64.getUrlEncoder().withoutPadding().encodeToString(firma(bytes));
  }

  @Override
  public UUID verificar(String token, UUID tenant, String consulta, Optional<UUID> filtro) {
    if (token.length() > MAX_TOKEN) {
      throw new IllegalArgumentException("Invalid cursor");
    }
    try {
      String[] partes = token.split("\\.", -1);
      if (partes.length != 2) {
        throw new IllegalArgumentException("Invalid cursor");
      }
      byte[] datos = Base64.getUrlDecoder().decode(partes[0]);
      byte[] recibida = Base64.getUrlDecoder().decode(partes[1]);
      if (!MessageDigest.isEqual(firma(datos), recibida)) {
        throw new IllegalArgumentException("Invalid cursor");
      }
      String texto = new String(datos, StandardCharsets.UTF_8);
      String[] campos = texto.split("\\|", -1);
      if (campos.length != 5) {
        throw new IllegalArgumentException("Invalid cursor");
      }
      UUID ultimo = UUID.fromString(campos[4]);
      if (!contenido(tenant, consulta, filtro, ultimo).equals(texto)) {
        throw new IllegalArgumentException("Invalid cursor");
      }
      return ultimo;
    } catch (IllegalArgumentException error) {
      throw new IllegalArgumentException("Invalid cursor");
    }
  }

  private static String contenido(
      UUID tenant, String consulta, Optional<UUID> filtro, UUID ultimo) {
    if (!consulta.equals("periods")
        && !consulta.equals("levels")
        && !consulta.equals("courses")
        && !consulta.equals("groups")) {
      throw new IllegalArgumentException("Invalid query");
    }
    return "1|"
        + tenant
        + "|"
        + consulta
        + "|"
        + filtro.map(UUID::toString).orElse("")
        + "|"
        + ultimo;
  }

  private byte[] firma(byte[] datos) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(clave);
      return mac.doFinal(datos);
    } catch (GeneralSecurityException error) {
      throw new IllegalStateException("Cursor signature unavailable", error);
    }
  }
}

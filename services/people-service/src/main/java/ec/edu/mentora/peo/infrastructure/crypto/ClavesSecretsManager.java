package ec.edu.mentora.peo.infrastructure.crypto;

import ec.edu.mentora.peo.infrastructure.crypto.SobreAesGcm.ClaveId;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;
import javax.sql.DataSource;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueRequest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Reads the external authority on every operation; it deliberately caches no secret. */
public final class ClavesSecretsManager implements GestorClaves {
  private final SecretsManagerClient cliente;
  private final DataSource fuente;
  private final String arn;
  private final ClaveId activa;
  private final UUID epoca;
  private final long limite;
  private final byte[] huella;
  private final ObjectMapper json = new ObjectMapper();

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification = "AWS client and DataSource are managed shared services.")
  public ClavesSecretsManager(SecretsManagerClient cliente, DataSource fuente, String arn) {
    this.cliente = java.util.Objects.requireNonNull(cliente);
    this.fuente = java.util.Objects.requireNonNull(fuente);
    if (arn == null || arn.isBlank()) {
      throw new IllegalArgumentException("Secret ARN required");
    }
    this.arn = arn;
    JsonNode estado = leer();
    activa = referencia(estado);
    epoca = epoca(estado);
    limite = limite(estado);
    byte[] inicial = clave(estado, activa);
    try {
      huella = huella(inicial);
    } finally {
      Arrays.fill(inicial, (byte) 0);
    }
  }

  @Override
  public ClaveId activa() {
    return activa;
  }

  @Override
  public byte[] reservarParaCifrado() {
    JsonNode estado = leer();
    validarActivo(estado);
    if (!activa.equals(referencia(estado))
        || !epoca.equals(epoca(estado))
        || limite != limite(estado)) {
      throw new IllegalStateException("Key authority changed; restart required");
    }
    byte[] clave = clave(estado, activa);
    try {
      if (!MessageDigest.isEqual(huella, huella(clave))) {
        throw new IllegalStateException("Active key material changed");
      }
      ClavesPostgres.reservar(fuente, activa, epoca, limite);
      return clave;
    } catch (RuntimeException error) {
      Arrays.fill(clave, (byte) 0);
      throw error;
    }
  }

  private static byte[] huella(byte[] clave) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(clave);
    } catch (NoSuchAlgorithmException error) {
      throw new IllegalStateException("Key digest unavailable");
    }
  }

  @Override
  public byte[] obtenerParaDescifrado(ClaveId referencia) {
    return clave(leer(), referencia);
  }

  private JsonNode leer() {
    try {
      String valor =
          cliente
              .getSecretValue(
                  GetSecretValueRequest.builder().secretId(arn).versionStage("AWSCURRENT").build())
              .secretString();
      if (valor == null || valor.isBlank()) {
        throw new IllegalStateException("Key authority unavailable");
      }
      return json.readTree(valor);
    } catch (RuntimeException error) {
      throw new IllegalStateException("Key authority unavailable");
    }
  }

  private static void validarActivo(JsonNode estado) {
    if (!estado.path("write_enabled").isBoolean() || !estado.path("write_enabled").asBoolean()) {
      throw new IllegalStateException("Encryption disabled");
    }
  }

  private static ClaveId referencia(JsonNode estado) {
    String id = estado.path("active_id").asString("");
    int version = estado.path("active_version").asInt(0);
    if (!estado.path("active_id").isString()
        || !estado.path("active_version").isIntegralNumber()
        || !id.matches("[A-Za-z0-9_-]{1,64}")
        || version < 1) {
      throw new IllegalStateException("Invalid active key reference");
    }
    return new ClaveId(id, version);
  }

  private static UUID epoca(JsonNode estado) {
    try {
      return UUID.fromString(estado.path("epoch").asString(""));
    } catch (IllegalArgumentException error) {
      throw new IllegalStateException("Invalid recovery epoch");
    }
  }

  private static long limite(JsonNode estado) {
    long limite = estado.path("max_encryptions").asLong(0);
    if (!estado.path("max_encryptions").isIntegralNumber() || limite < 1 || limite > 1_000_000) {
      throw new IllegalStateException("Invalid key limit");
    }
    return limite;
  }

  private static byte[] clave(JsonNode estado, ClaveId referencia) {
    try {
      String valor =
          estado.path("keys").path(referencia.id() + ":" + referencia.version()).asString("");
      byte[] clave = Base64.getDecoder().decode(valor);
      if (clave.length != 32) {
        Arrays.fill(clave, (byte) 0);
        throw new IllegalStateException("Key unavailable");
      }
      return clave;
    } catch (IllegalArgumentException error) {
      throw new IllegalStateException("Key unavailable");
    }
  }
}

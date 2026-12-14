package ec.edu.mentora.peo.infrastructure.crypto;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Objects;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Candidate only: no runtime wiring or approved wire format and key provider. */
public final class SobreAesGcm {
  private static final int FORMATO = 1;
  private static final int NONCE_BYTES = 12;
  private static final int TAG_BYTES = 16;
  private final SecureRandom random = new SecureRandom();

  /** An externally managed key reference; version changes when key material changes. */
  public record ClaveId(String id, int version) {
    public ClaveId {
      Objects.requireNonNull(id);
      if (id.isBlank() || id.length() > 256 || version < 1) {
        throw new IllegalArgumentException("Invalid key reference");
      }
    }
  }

  /** Values from the authorized request and record, never trusted from the envelope. */
  public record Contexto(UUID tenant, UUID registro, String proposito) {
    public Contexto {
      Objects.requireNonNull(tenant);
      Objects.requireNonNull(registro);
      Objects.requireNonNull(proposito);
      if (proposito.isBlank() || proposito.length() > 256) {
        throw new IllegalArgumentException("Invalid purpose");
      }
    }
  }

  /** Ciphertext includes its 128-bit authentication tag. */
  public static final class Sobre {
    private final int formato;
    private final ClaveId clave;
    private final byte[] nonce;
    private final byte[] cifrado;

    public Sobre(int formato, ClaveId clave, byte[] nonce, byte[] cifrado) {
      this.clave = Objects.requireNonNull(clave);
      this.nonce = Objects.requireNonNull(nonce).clone();
      this.cifrado = Objects.requireNonNull(cifrado).clone();
      if (formato != FORMATO || nonce.length != NONCE_BYTES || cifrado.length < TAG_BYTES) {
        throw new IllegalArgumentException("Invalid envelope");
      }
      this.formato = formato;
    }

    public int formato() {
      return formato;
    }

    public ClaveId clave() {
      return clave;
    }

    public byte[] nonce() {
      return nonce.clone();
    }

    public byte[] cifrado() {
      return cifrado.clone();
    }
  }

  public Sobre sellar(byte[] texto, byte[] clave, ClaveId referencia, Contexto contexto) {
    Objects.requireNonNull(texto);
    byte[] nonce = new byte[NONCE_BYTES];
    random.nextBytes(nonce);
    return new Sobre(
        FORMATO,
        referencia,
        nonce,
        procesar(Cipher.ENCRYPT_MODE, clave, referencia, contexto, nonce, texto));
  }

  /** Caller resolves and supplies the key identified by the envelope. */
  public byte[] abrir(Sobre sobre, byte[] clave, Contexto contexto) {
    Objects.requireNonNull(sobre);
    return procesar(
        Cipher.DECRYPT_MODE, clave, sobre.clave(), contexto, sobre.nonce(), sobre.cifrado());
  }

  private static byte[] procesar(
      int modo, byte[] clave, ClaveId referencia, Contexto contexto, byte[] nonce, byte[] entrada) {
    Objects.requireNonNull(clave);
    Objects.requireNonNull(referencia);
    Objects.requireNonNull(contexto);
    if (clave.length != 32) {
      throw new IllegalArgumentException("AES-256 key required");
    }
    try {
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(modo, new SecretKeySpec(clave, "AES"), new GCMParameterSpec(128, nonce));
      cipher.updateAAD(aad(referencia, contexto));
      return cipher.doFinal(entrada);
    } catch (GeneralSecurityException error) {
      throw new IllegalArgumentException("Envelope cannot be authenticated");
    }
  }

  private static byte[] aad(ClaveId clave, Contexto contexto) {
    try {
      var bytes = new ByteArrayOutputStream();
      var out = new DataOutputStream(bytes);
      out.writeInt(FORMATO);
      escribir(out, clave.id());
      out.writeInt(clave.version());
      escribir(out, contexto.tenant().toString());
      escribir(out, contexto.registro().toString());
      escribir(out, contexto.proposito());
      return bytes.toByteArray();
    } catch (IOException impossible) {
      throw new IllegalStateException("Cannot encode context");
    }
  }

  private static void escribir(DataOutputStream out, String valor) throws IOException {
    byte[] bytes = valor.getBytes(StandardCharsets.UTF_8);
    out.writeInt(bytes.length);
    out.write(bytes);
  }
}

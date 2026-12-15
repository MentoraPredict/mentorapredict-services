package ec.edu.mentora.peo.infrastructure.crypto;

import ec.edu.mentora.peo.infrastructure.crypto.SobreAesGcm.ClaveId;
import ec.edu.mentora.peo.infrastructure.crypto.SobreAesGcm.Sobre;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Bounded, canonical binary envelope. Parsing alone does not authenticate ciphertext. */
public final class CodecSobre {
  private static final int MAGIC = 0x50454f31;
  private static final int MAX_CIPHER = 1_048_592;

  public byte[] serializar(Sobre sobre) {
    byte[] id = sobre.clave().id().getBytes(StandardCharsets.UTF_8);
    byte[] nonce = sobre.nonce();
    byte[] ciphertext = sobre.cifrado();
    if (id.length < 1 || id.length > 256 || ciphertext.length > MAX_CIPHER) {
      throw new IllegalArgumentException("Invalid envelope");
    }
    return ByteBuffer.allocate(4 + 4 + 4 + id.length + 4 + 12 + 4 + ciphertext.length)
        .putInt(MAGIC)
        .putInt(sobre.formato())
        .putInt(id.length)
        .put(id)
        .putInt(sobre.clave().version())
        .put(nonce)
        .putInt(ciphertext.length)
        .put(ciphertext)
        .array();
  }

  public Sobre leer(byte[] bytes) {
    try {
      if (bytes.length > MAX_CIPHER + 284) {
        throw new IllegalArgumentException("Invalid envelope");
      }
      ByteBuffer data = ByteBuffer.wrap(bytes);
      if (data.getInt() != MAGIC || data.getInt() != 1) {
        throw new IllegalArgumentException("Invalid envelope");
      }
      String id = leerId(data);
      int version = data.getInt();
      byte[] nonce = new byte[12];
      data.get(nonce);
      int length = data.getInt();
      if (length < 16 || length > MAX_CIPHER || data.remaining() != length) {
        throw new IllegalArgumentException("Invalid envelope");
      }
      byte[] ciphertext = new byte[length];
      data.get(ciphertext);
      return new Sobre(1, new ClaveId(id, version), nonce, ciphertext);
    } catch (java.nio.BufferUnderflowException failure) {
      throw new IllegalArgumentException("Invalid envelope");
    }
  }

  private static String leerId(ByteBuffer data) {
    int idLength = data.getInt();
    if (idLength < 1 || idLength > 256 || data.remaining() < idLength + 20) {
      throw new IllegalArgumentException("Invalid envelope");
    }
    byte[] idBytes = new byte[idLength];
    data.get(idBytes);
    String id = new String(idBytes, StandardCharsets.UTF_8);
    if (!Arrays.equals(idBytes, id.getBytes(StandardCharsets.UTF_8))) {
      throw new IllegalArgumentException("Invalid envelope");
    }
    return id;
  }
}

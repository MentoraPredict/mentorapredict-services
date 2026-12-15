package ec.edu.mentora.peo.infrastructure.crypto;

import ec.edu.mentora.peo.infrastructure.crypto.SobreAesGcm.Contexto;
import java.util.Arrays;

/** Infrastructure only; callers must supply an authorized tenant and record context. */
public final class CifradoPersonal {
  private final GestorClaves claves;
  private final SobreAesGcm cifrador = new SobreAesGcm();
  private final CodecSobre codec = new CodecSobre();

  public CifradoPersonal(GestorClaves claves) {
    this.claves = claves;
  }

  public byte[] sellar(byte[] texto, Contexto contexto) {
    if (texto.length > 1_048_576) {
      throw new IllegalArgumentException("Input too large");
    }
    byte[] clave = claves.reservarParaCifrado();
    try {
      return codec.serializar(cifrador.sellar(texto, clave, claves.activa(), contexto));
    } finally {
      Arrays.fill(clave, (byte) 0);
    }
  }

  public byte[] abrir(byte[] datos, Contexto contexto) {
    var sobre = codec.leer(datos);
    byte[] clave = claves.obtenerParaDescifrado(sobre.clave());
    try {
      return cifrador.abrir(sobre, clave, contexto);
    } finally {
      Arrays.fill(clave, (byte) 0);
    }
  }
}

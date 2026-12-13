package ec.edu.mentora.peo.domain;

import java.util.Arrays;

/** Opaque nonempty bytes submitted as ciphertext; their authenticity is not verified here. */
public final class DatosPersonalesCifrados {
  private final byte[] valor;

  public DatosPersonalesCifrados(byte[] valor) {
    if (valor == null || valor.length == 0) {
      throw new IllegalArgumentException("Encrypted personal data is required");
    }
    this.valor = valor.clone();
  }

  public byte[] valor() {
    return valor.clone();
  }

  @Override
  public boolean equals(Object otro) {
    return otro instanceof DatosPersonalesCifrados datos && Arrays.equals(valor, datos.valor);
  }

  @Override
  public int hashCode() {
    return Arrays.hashCode(valor);
  }
}

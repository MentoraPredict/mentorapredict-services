package ec.edu.mentora.peo.infrastructure.crypto;

import ec.edu.mentora.peo.infrastructure.crypto.SobreAesGcm.ClaveId;

/**
 * Resolves trusted references and durably reserves use before encryption. Implementations must keep
 * the active reference stable throughout their lifetime. A future KMS adapter may unwrap registered
 * data keys; it must not export a KMS key or trust arbitrary IDs.
 */
public interface GestorClaves {
  ClaveId activa();

  byte[] reservarParaCifrado();

  byte[] obtenerParaDescifrado(ClaveId referencia);
}

package ec.edu.mentora.peo.application.port.out;

import java.util.UUID;

/** Encrypts input using the authenticated tenant and the assigned person identifier. */
public interface CifradoDatosPersonalesPort {
  byte[] sellar(byte[] datos, UUID tenant, UUID persona);
}

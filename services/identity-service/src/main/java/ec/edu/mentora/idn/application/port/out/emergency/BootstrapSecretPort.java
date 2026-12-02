package ec.edu.mentora.idn.application.port.out.emergency;

import java.util.UUID;

/** The secret set at installation to create the first emergency administrator. */
public interface BootstrapSecretPort {
  /** False when the installation set no secret for that institution. */
  boolean matches(UUID institutionId, String secret);
}

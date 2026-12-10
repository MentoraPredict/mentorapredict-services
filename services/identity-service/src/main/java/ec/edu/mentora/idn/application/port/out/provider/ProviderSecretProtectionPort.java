package ec.edu.mentora.idn.application.port.out.provider;

import java.util.UUID;

/** Protects provider credentials at rest, binding each value to its institution. */
public interface ProviderSecretProtectionPort {
  String protect(UUID institutionId, String secret);

  String recover(UUID institutionId, String protectedSecret);
}

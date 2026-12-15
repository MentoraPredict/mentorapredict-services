package ec.edu.mentora.aca.infrastructure.outbox;

import java.util.List;
import java.util.UUID;

/** Trusted, externally provisioned tenant list for the relay; no default provider is configured. */
public interface TenantsRelayAcademico {
  List<UUID> tenants();
}

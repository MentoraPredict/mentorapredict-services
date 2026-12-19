package ec.edu.mentora.aud.application.port.out;

import java.util.List;
import java.util.UUID;

/** The institutions that have records. */
public interface TenantRegistry {
  List<UUID> tenants();
}

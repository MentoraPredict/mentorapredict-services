package ec.edu.mentora.idn.application.port.out.account;

import java.util.UUID;

/** Person information must come from an agreed, institution-scoped source. */
public interface PersonLookupPort {
  boolean existsInInstitution(UUID institutionId, UUID personId);
}

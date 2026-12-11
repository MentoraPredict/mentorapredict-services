package ec.edu.mentora.tenant.application.port.out;

import ec.edu.mentora.tenant.domain.institution.InstitutionStatus;
import java.util.UUID;

/** Where the state of the institution is published for the API Gateway authorizer. */
public interface InstitutionStatePort {

  void publish(UUID institutionId, InstitutionStatus status);
}

package ec.edu.mentora.idn.application.port.in.role;

import java.util.UUID;

/** Reads the roles of one user of an institution. */
public interface ReadUserRolesUseCase {
  UserRolesResult execute(UUID institutionId, UUID userId);
}

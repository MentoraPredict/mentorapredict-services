package ec.edu.mentora.idn.application.port.in.role;

import java.util.UUID;

/** Gives a base or custom role to a user of the institution. Repeating the request is safe. */
public interface AssignUserRoleUseCase {
  UserRolesResult execute(UUID institutionId, UUID userId, String role);
}

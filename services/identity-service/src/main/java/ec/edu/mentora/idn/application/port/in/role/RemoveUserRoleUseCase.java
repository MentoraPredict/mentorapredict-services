package ec.edu.mentora.idn.application.port.in.role;

import java.util.UUID;

/**
 * Takes a role from a user and ends the sessions of that user, so no token already issued keeps it.
 * Repeating the request is safe.
 */
public interface RemoveUserRoleUseCase {
  UserRolesResult execute(UUID institutionId, UUID userId, String role);
}

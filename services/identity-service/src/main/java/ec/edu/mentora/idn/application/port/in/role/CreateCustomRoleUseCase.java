package ec.edu.mentora.idn.application.port.in.role;

import java.util.Collection;
import java.util.UUID;

/** Defines a role of an institution from permissions of the catalogue. */
public interface CreateCustomRoleUseCase {
  CreateCustomRoleResult execute(UUID institutionId, String name, Collection<String> permissions);
}

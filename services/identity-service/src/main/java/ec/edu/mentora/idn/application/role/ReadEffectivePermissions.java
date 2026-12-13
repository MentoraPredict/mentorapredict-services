package ec.edu.mentora.idn.application.role;

import ec.edu.mentora.idn.application.port.in.role.EffectivePermissionsUseCase;
import ec.edu.mentora.idn.application.port.out.emergency.EmergencyAccountStorePort;
import ec.edu.mentora.idn.application.port.out.role.CustomRoleStorePort;
import ec.edu.mentora.idn.application.port.out.role.UserRoleStorePort;
import ec.edu.mentora.idn.domain.role.CustomRole.BaseRole;
import ec.edu.mentora.idn.domain.role.EffectivePermissions;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Set;
import java.util.UUID;

/**
 * Computes what a member may do from the roles kept here, not from those of their token, so a role
 * just given counts without a new token. An emergency administrator is not a user and holds no
 * stored role: it administers its institution, as its token says.
 */
@UseCase
public final class ReadEffectivePermissions implements EffectivePermissionsUseCase {

  private final UserRoleStorePort userRoles;
  private final CustomRoleStorePort customRoles;
  private final EmergencyAccountStorePort emergencyAccounts;

  public ReadEffectivePermissions(
      UserRoleStorePort userRoles,
      CustomRoleStorePort customRoles,
      EmergencyAccountStorePort emergencyAccounts) {
    this.userRoles = userRoles;
    this.customRoles = customRoles;
    this.emergencyAccounts = emergencyAccounts;
  }

  @Override
  public EffectivePermissions read(UUID institutionId, UUID userId) {
    Set<String> held =
        userRoles.find(institutionId, userId).orElseGet(() -> rolesOfNoUser(institutionId, userId));
    return EffectivePermissions.of(held, customRoles.findAll(institutionId));
  }

  private Set<String> rolesOfNoUser(UUID institutionId, UUID accountId) {
    return emergencyAccounts.isActive(institutionId, accountId)
        ? Set.of(BaseRole.ADM.name())
        : Set.of();
  }
}

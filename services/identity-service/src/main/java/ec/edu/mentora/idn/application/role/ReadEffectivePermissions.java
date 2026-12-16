package ec.edu.mentora.idn.application.role;

import ec.edu.mentora.idn.application.port.in.role.EffectivePermissionsUseCase;
import ec.edu.mentora.idn.application.port.out.account.UserIdentityStorePort;
import ec.edu.mentora.idn.application.port.out.emergency.EmergencyAccountStorePort;
import ec.edu.mentora.idn.application.port.out.role.CustomRoleStorePort;
import ec.edu.mentora.idn.application.port.out.role.UserRoleStorePort;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.idn.domain.account.KeycloakAccount.ExternalIdentity;
import ec.edu.mentora.idn.domain.role.CustomRole.BaseRole;
import ec.edu.mentora.idn.domain.role.EffectivePermissions;
import ec.edu.mentora.platform.stereotype.UseCase;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Computes what a member may do from the roles and direct permissions kept here, not from the roles
 * of their token, so a change counts without a new token. An emergency administrator is not a user
 * and holds no stored role: it administers its institution, as its token says.
 */
@UseCase
@SuppressFBWarnings(
    value = "EI2",
    justification = "The constructor receives collaborators (ports), not values that can leak.")
public final class ReadEffectivePermissions implements EffectivePermissionsUseCase {

  private final UserRoleStorePort userRoles;
  private final CustomRoleStorePort customRoles;
  private final EmergencyAccountStorePort emergencyAccounts;

  private final UserIdentityStorePort identities;

  public ReadEffectivePermissions(
      UserRoleStorePort userRoles,
      CustomRoleStorePort customRoles,
      EmergencyAccountStorePort emergencyAccounts,
      UserIdentityStorePort identities) {
    this.identities = identities;
    this.userRoles = userRoles;
    this.customRoles = customRoles;
    this.emergencyAccounts = emergencyAccounts;
  }

  @Override
  public EffectivePermissions read(UUID institutionId, UUID userId) {
    Set<String> held =
        userRoles.find(institutionId, userId).orElseGet(() -> rolesOfNoUser(institutionId, userId));
    return EffectivePermissions.of(
        held,
        customRoles.findAll(institutionId),
        userRoles.findDirect(institutionId, userId).orElse(List.of()));
  }

  @Override
  public EffectivePermissions readForAccount(UUID institutionId, UUID accountId) {
    return identities
        .findUser(institutionId, ownAccount(institutionId, accountId))
        .map(userId -> read(institutionId, userId))
        .orElseGet(() -> EffectivePermissions.of(Set.of(), List.of(), List.of()));
  }

  /** How an account of the Keycloak of the institution is known among the identities of a user. */
  static ExternalIdentity ownAccount(UUID institutionId, UUID accountId) {
    return new ExternalIdentity(AccessProviders.ownAccountsId(institutionId), accountId.toString());
  }

  private Set<String> rolesOfNoUser(UUID institutionId, UUID accountId) {
    return emergencyAccounts.isActive(institutionId, accountId)
        ? Set.of(BaseRole.ADM.name())
        : Set.of();
  }
}

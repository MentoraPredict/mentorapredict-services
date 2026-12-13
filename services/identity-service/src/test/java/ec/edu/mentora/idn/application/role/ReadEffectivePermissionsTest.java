package ec.edu.mentora.idn.application.role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.account.UserIdentityStorePort;
import ec.edu.mentora.idn.application.port.out.emergency.EmergencyAccountStorePort;
import ec.edu.mentora.idn.application.port.out.role.CustomRoleStorePort;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.idn.domain.account.KeycloakAccount.ExternalIdentity;
import ec.edu.mentora.idn.domain.role.BaseRolePermissions;
import ec.edu.mentora.idn.domain.role.BaseRolePermissions.Grant;
import ec.edu.mentora.idn.domain.role.BaseRolePermissions.Scope;
import ec.edu.mentora.idn.domain.role.CustomRole;
import ec.edu.mentora.idn.domain.role.DirectPermission;
import ec.edu.mentora.idn.domain.role.DirectPermission.Effect;
import ec.edu.mentora.idn.domain.role.EffectivePermissions;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReadEffectivePermissionsTest {

  private final UUID institution = UUID.randomUUID();
  private final UUID user = UUID.randomUUID();
  private final InMemoryUserRoleStore userRoles = new InMemoryUserRoleStore(institution);
  private final CustomRoleStorePort customRoles = mock(CustomRoleStorePort.class);
  private final EmergencyAccountStorePort emergency = mock(EmergencyAccountStorePort.class);
  private final UserIdentityStorePort identities = mock(UserIdentityStorePort.class);
  private final ReadEffectivePermissions useCase =
      new ReadEffectivePermissions(userRoles, customRoles, emergency, identities);

  @Test
  void aBaseRoleGivesItsColumnOfTheMatrix() {
    userRoles.register(user, "DOC");

    List<Grant> grants = read().grants();

    assertThat(grants).isEqualTo(BaseRolePermissions.of(List.of("DOC")));
    assertThat(grants)
        .contains(
            new Grant("grd.grade.read", Set.of(Scope.CLASSES, Scope.TUTORED)),
            new Grant("grd.grade.update", Set.of(Scope.CLASSES)));
  }

  @Test
  void severalRolesJoinTheScopesOfAPermissionOnce() {
    userRoles.register(user, "DOC", "INS");

    List<Grant> grants = read().grants();

    assertThat(grants)
        .filteredOn(grant -> grant.permission().equals("grd.grade.read"))
        .containsExactly(
            new Grant("grd.grade.read", Set.of(Scope.INSTITUTION, Scope.CLASSES, Scope.TUTORED)));
    assertThat(grants).extracting(Grant::permission).isSorted().doesNotHaveDuplicates();
  }

  @Test
  void aMemberWithoutRolesOnlyHasTheBaseline() {
    userRoles.register(user);

    assertThat(read().grants()).isEqualTo(BaseRolePermissions.baseline());
  }

  @Test
  void aCustomRoleReachesTheWidestScopeOfItsPermissions() {
    CustomRole coordinator = role("grd.grade.approve", "grd.grade.update");
    when(customRoles.findAll(institution)).thenReturn(List.of(coordinator));
    userRoles.register(user, coordinator.tokenValue());

    assertThat(read().grants())
        .contains(
            new Grant("grd.grade.approve", Set.of(Scope.INSTITUTION)),
            new Grant("grd.grade.update", Set.of(Scope.CLASSES)))
        .hasSize(BaseRolePermissions.baseline().size() + 2);
  }

  @Test
  void aCustomRoleOfAnotherInstitutionGrantsNothing() {
    CustomRole foreign = role("grd.grade.approve");
    when(customRoles.findAll(UUID.randomUUID())).thenReturn(List.of(foreign));
    userRoles.register(user, foreign.tokenValue());

    assertThat(read().grants()).isEqualTo(BaseRolePermissions.baseline());
  }

  @Test
  void onlyTheCustomRolesTheUserHoldsAndTheInstitutionStillHasCount() {
    when(customRoles.findAll(institution)).thenReturn(List.of(role("grd.grade.approve")));
    userRoles.register(user, "CUSTOM:" + UUID.randomUUID());

    assertThat(read().grants()).isEqualTo(BaseRolePermissions.baseline());
  }

  @Test
  void anEmergencyAdministratorIsNotAUserAndAdministers() {
    when(emergency.isActive(institution, user)).thenReturn(true);

    assertThat(read().grants()).isEqualTo(BaseRolePermissions.of(List.of("ADM")));
  }

  @Test
  void somebodyUnknownOnlyHasTheBaseline() {
    assertThat(read().grants()).isEqualTo(BaseRolePermissions.baseline());
  }

  @Test
  void theVersionOnlyChangesWithTheGrants() {
    userRoles.register(user, "DOC", "INS");
    String version = read().version();
    UUID another = UUID.randomUUID();
    userRoles.register(another, "INS", "DOC", "CUSTOM:" + UUID.randomUUID());

    assertThat(useCase.read(institution, another).version()).isEqualTo(version);
    assertThat(version).matches("[0-9a-f]{16}");

    userRoles.register(user, "DOC");
    assertThat(read().version()).isNotEqualTo(version);
  }

  @Test
  void anAccountOfKeycloakHasTheRolesOfTheUserItIsLinkedTo() {
    UUID account = UUID.randomUUID();
    when(identities.findUser(institution, linked(account))).thenReturn(Optional.of(user));
    userRoles.register(user, "DOC");

    assertThat(useCase.readForAccount(institution, account).grants())
        .isEqualTo(BaseRolePermissions.of(List.of("DOC")));
  }

  @Test
  void anUnlinkedAccountDoesNotKeepTheRolesOfTheUserWithItsIdentifier() {
    userRoles.register(user, "ADM");
    when(identities.findUser(institution, linked(user))).thenReturn(Optional.empty());

    assertThat(useCase.readForAccount(institution, user).grants())
        .isEqualTo(BaseRolePermissions.baseline());
  }

  private ExternalIdentity linked(UUID account) {
    return new ExternalIdentity(AccessProviders.ownAccountsId(institution), account.toString());
  }

  @Test
  void aDenialWinsOverWhatTheRoleGives() {
    userRoles.register(user, "DOC");
    deny("grd.grade.update");

    EffectivePermissions effective = read();

    assertThat(effective.grants())
        .extracting(Grant::permission)
        .doesNotContain("grd.grade.update")
        .contains("grd.grade.read");
    assertThat(effective.denials())
        .containsExactly(new Grant("grd.grade.update", Set.of(Scope.CLASSES)));
  }

  @Test
  void aDenialOfOneScopeKeepsTheOthers() {
    userRoles.register(user, "DOC");
    deny("grd.grade.read", Scope.TUTORED);

    assertThat(read().grants()).contains(new Grant("grd.grade.read", Set.of(Scope.CLASSES)));
  }

  @Test
  void aDirectGrantAddsToTheRolesAndADenialWinsOverIt() {
    userRoles.register(user, "DOC");
    userRoles.keepDirect(
        institution, user, direct(Effect.GRANT, "aud.log.read", Scope.INSTITUTION), null);

    assertThat(read().grants()).contains(new Grant("aud.log.read", Set.of(Scope.INSTITUTION)));

    deny("aud.log.read");

    assertThat(read().grants()).extracting(Grant::permission).doesNotContain("aud.log.read");
  }

  @Test
  void theVersionChangesWithADenialThatTakesNothingAway() {
    userRoles.register(user, "DOC");
    String version = read().version();

    deny("aud.log.read");

    assertThat(read().version()).isNotEqualTo(version);
  }

  @Test
  void doesNotHideThatTheStorageIsDown() {
    userRoles.goDown();

    assertThatThrownBy(this::read).isInstanceOf(ServiceUnavailableException.class);
  }

  private EffectivePermissions read() {
    return useCase.read(institution, user);
  }

  private void deny(String permission, Scope... scopes) {
    userRoles.keepDirect(institution, user, direct(Effect.DENY, permission, scopes), null);
  }

  private static DirectPermission direct(Effect effect, String permission, Scope... scopes) {
    return new DirectPermission(effect, permission, Set.of(scopes));
  }

  private static CustomRole role(String... permissions) {
    return new CustomRole(UUID.randomUUID(), "Area coordinator", Set.of(permissions));
  }
}

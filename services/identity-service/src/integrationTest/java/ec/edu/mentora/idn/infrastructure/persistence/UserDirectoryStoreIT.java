package ec.edu.mentora.idn.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.idn.application.account.ManageUserDirectory;
import ec.edu.mentora.idn.application.port.in.account.UserDirectoryUseCase.ProfileRequest;
import ec.edu.mentora.idn.application.port.in.account.UserDirectoryUseCase.UpdateResult;
import ec.edu.mentora.idn.application.port.in.role.CustomRoleUseCase.DeleteOutcome;
import ec.edu.mentora.idn.application.port.out.role.CustomRoleStorePort.SaveOutcome;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.account.DirectoryUser;
import ec.edu.mentora.idn.domain.history.HistoryRecord.HistoryAction;
import ec.edu.mentora.idn.domain.history.HistoryRecord.HistorySubject;
import ec.edu.mentora.idn.domain.role.CustomRole;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcAccountOutbox.RoleDefinitionChange;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Verifies the list of users and the changes of custom roles against PostgreSQL. */
class UserDirectoryStoreIT {
  private static final InvitationDatabase DATABASE = new InvitationDatabase();
  private static final String PHOTO = "https://school.example/ana.png";

  private final UUID institution = UUID.randomUUID();
  private final InstitutionJdbc db = DATABASE.jdbc();

  @BeforeAll
  static void startDatabase() {
    DATABASE.start();
  }

  @AfterAll
  static void stopDatabase() {
    DATABASE.close();
  }

  @AfterEach
  void leaveTheInstitution() {
    TenantContext.clear();
  }

  @Test
  void listsAUserWithTheirNamesAndKeepsWhatChangedOutOfTheHistory() {
    TenantContext.set(institution);
    var accounts = new LocalAccountFixture(DATABASE, institution);
    UUID user = accounts.createFor(UUID.randomUUID()).userId();
    var directory =
        new ManageUserDirectory(new JdbcUserDirectoryStore(db, new HistoryStatements(db)));

    DirectoryUser created = directory.list(institution).getFirst();
    assertThat(created.userId()).isEqualTo(user);
    assertThat(created.username()).isEqualTo("mjperez");
    assertThat(created.profile().surname()).isEqualTo("Pérez");
    assertThat(created.method()).isEqualTo(ProviderKind.LOCAL);
    assertThat(created.active()).isTrue();

    UpdateResult changed =
        directory.update(
            institution, user, new ProfileRequest("Ana", null, "Vega", PHOTO), UUID.randomUUID());

    assertThat(changed.status()).isEqualTo(UpdateResult.Status.UPDATED);
    DirectoryUser kept = directory.find(institution, user).orElseThrow();
    assertThat(kept.profile().firstName()).isEqualTo("Ana");
    assertThat(kept.profile().secondName()).isNull();
    assertThat(kept.profile().picture()).isEqualTo(PHOTO);
    var entry = new JdbcHistoryStore(db).latest(institution, HistorySubject.user(user)).getFirst();
    assertThat(entry.content().action()).isEqualTo(HistoryAction.USER_PROFILE_CHANGED);
    assertThat(entry.content().changes())
        .allSatisfy(
            change -> {
              assertThat(change.before()).isNull();
              assertThat(change.after()).isNull();
            });
  }

  @Test
  void changesAndDeletesARoleOnlyWhileNobodyHoldsIt() {
    TenantContext.set(institution);
    var statements = new PermissionChangeStatements(db);
    var roles = new JdbcCustomRoleStore(db, statements);
    var outbox = new JdbcAccountOutbox(db);
    UUID user = UUID.randomUUID();
    DATABASE.seed(db, institution, UUID.randomUUID(), user);
    TenantContext.set(institution);
    UUID id = UUID.randomUUID();
    roles.save(institution, new CustomRole(id, "Coordinator", Set.of("grd.grade.read")));
    roles.save(institution, new CustomRole(UUID.randomUUID(), "Tutor", Set.of("grd.grade.read")));

    assertThat(roles.replace(institution, new CustomRole(id, "tutor", Set.of("grd.grade.read"))))
        .isEqualTo(SaveOutcome.NAME_TAKEN);
    assertThat(
            roles.replace(institution, new CustomRole(id, "Lead", Set.of("att.attendance.read"))))
        .isEqualTo(SaveOutcome.SAVED);

    new JdbcUserRoleStore(db, statements).give(institution, user, CustomRole.tokenValue(id));
    assertThat(roles.delete(institution, id)).isEqualTo(DeleteOutcome.IN_USE);
    new JdbcUserRoleStore(db, statements).take(institution, user, CustomRole.tokenValue(id));
    assertThat(roles.delete(institution, id)).isEqualTo(DeleteOutcome.DELETED);
    assertThat(roles.delete(institution, id)).isEqualTo(DeleteOutcome.NOT_FOUND);

    List<RoleDefinitionChange> announced = new ArrayList<>();
    while (outbox.deliverRoleDefinitionChange(institution, announced::add)) {
      assertThat(announced).hasSizeLessThan(5);
    }
    assertThat(announced)
        .extracting(RoleDefinitionChange::before, RoleDefinitionChange::after)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple("grd.grade.read", "att.attendance.read"),
            org.assertj.core.groups.Tuple.tuple("att.attendance.read", null));
  }
}

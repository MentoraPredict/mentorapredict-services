package ec.edu.mentora.idn.infrastructure.persistence;

import static ec.edu.mentora.idn.domain.access.ProviderKind.ACTIVE_DIRECTORY;
import static ec.edu.mentora.idn.domain.access.ProviderKind.KEYCLOAK;
import static ec.edu.mentora.idn.domain.access.ProviderKind.OIDC;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import ec.edu.mentora.idn.domain.access.AccessProvider;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Verifies that the saved access methods survive the change to a list of providers. */
class AccessProviderMigrationIT {
  private static final InvitationDatabase DATABASE = new InvitationDatabase();

  @BeforeAll
  static void startWithTheFixedMethods() {
    DATABASE.startAt("8");
  }

  @AfterAll
  static void stopDatabase() {
    DATABASE.close();
  }

  @Test
  void keepsWhatAnInstitutionHadSaved() {
    UUID institution = UUID.randomUUID();
    saveFixedMethods(institution);

    DATABASE.migrateTo("latest");

    assertThat(providersOf(institution).providers())
        .extracting(AccessProvider::kind, AccessProvider::name, AccessProvider::enabled)
        .containsExactly(
            tuple(ACTIVE_DIRECTORY, "Active Directory", true),
            tuple(KEYCLOAK, "Cuentas propias", true),
            tuple(OIDC, "Federación", false));
    assertThat(providersOf(institution).providers().get(1).id())
        .isEqualTo(AccessProviders.ownAccountsId(institution));
  }

  /** Writes the rows as the previous version did, under the institution they belong to. */
  private static void saveFixedMethods(UUID institution) {
    InstitutionJdbc db = DATABASE.jdbc();
    TenantContext.set(institution);
    try {
      db.run(
          institution,
          () ->
              db.jdbc()
                  .update(
                      """
                      insert into idn.institution_access_methods
                        (tenant_id, method, enabled, sort_order)
                      values (?, 'ACTIVE_DIRECTORY', true, 0), (?, 'OWN_ACCOUNTS', true, 1),
                             (?, 'FEDERATION', false, 2)
                      """,
                      institution,
                      institution,
                      institution));
    } finally {
      TenantContext.clear();
    }
  }

  private static AccessProviders providersOf(UUID institution) {
    JdbcAccessProviderStore store =
        new JdbcAccessProviderStore(DATABASE.jdbc(), new HistoryStatements(DATABASE.jdbc()));
    TenantContext.set(institution);
    try {
      return store.find(institution).orElseThrow();
    } finally {
      TenantContext.clear();
    }
  }
}

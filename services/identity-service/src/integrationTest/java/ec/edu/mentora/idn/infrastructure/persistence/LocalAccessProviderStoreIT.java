package ec.edu.mentora.idn.infrastructure.persistence;

import static ec.edu.mentora.idn.domain.access.ProviderKind.LOCAL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.access.AccessProvider;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

/** Verifies that the database keeps the provider of local accounts, and only one of them. */
class LocalAccessProviderStoreIT {
  private static final InvitationDatabase DATABASE = new InvitationDatabase();

  @BeforeAll
  static void startDatabase() {
    DATABASE.start();
  }

  @AfterAll
  static void stopDatabase() {
    DATABASE.close();
  }

  @Test
  void keepsOneProviderOfLocalAccountsPerInstitution() {
    UUID institution = UUID.randomUUID();
    InstitutionJdbc db = DATABASE.jdbc();
    JdbcAccessProviderStore store = new JdbcAccessProviderStore(db, new HistoryStatements(db));
    AccessProvider local = new AccessProvider(UUID.randomUUID(), LOCAL, "Cuentas locales", false);

    TenantContext.set(institution);
    try {
      AccessProvider own = AccessProviders.keycloakAccounts(institution);
      store.save(institution, new AccessProviders(List.of(own, local)));

      assertThat(store.find(institution).orElseThrow().providers()).contains(local);
      assertThatThrownBy(
              () ->
                  store.save(
                      institution,
                      new AccessProviders(
                          List.of(
                              own, new AccessProvider(UUID.randomUUID(), LOCAL, "Otras", false)))))
          .isInstanceOf(ServiceUnavailableException.class);
    } finally {
      TenantContext.clear();
    }
  }

  @Test
  void theHistorySaysInWordsThatAMethodWasTurnedOn() {
    UUID institution = UUID.randomUUID();
    InstitutionJdbc db = DATABASE.jdbc();
    JdbcAccessProviderStore store = new JdbcAccessProviderStore(db, new HistoryStatements(db));
    AccessProvider own = AccessProviders.keycloakAccounts(institution);
    AccessProvider local = new AccessProvider(UUID.randomUUID(), LOCAL, "Cuentas locales", false);
    AccessProvider enabled = new AccessProvider(local.id(), LOCAL, local.name(), true);

    TenantContext.set(institution);
    SecurityContextHolder.getContext()
        .setAuthentication(new TestingAuthenticationToken(UUID.randomUUID().toString(), "", "ADM"));
    try {
      store.save(institution, new AccessProviders(List.of(own, local)));
      store.save(institution, new AccessProviders(List.of(own, enabled)));

      List<String> changes =
          db.run(
              institution,
              () ->
                  db.jdbc()
                      .queryForList(
                          "select changes::text from idn.history_entries"
                              + " where subject_id = ? and action = 'PROVIDER_UPDATED'",
                          String.class,
                          local.id()));
      assertThat(changes)
          .singleElement()
          .asString()
          .contains("Desactivado", "Activo")
          .doesNotContain("true", "false");
    } finally {
      SecurityContextHolder.clearContext();
      TenantContext.clear();
    }
  }
}

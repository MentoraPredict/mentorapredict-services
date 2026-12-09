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
    JdbcAccessProviderStore store = new JdbcAccessProviderStore(db);
    AccessProvider local = new AccessProvider(UUID.randomUUID(), LOCAL, "Cuentas locales", false);

    TenantContext.set(institution);
    try {
      AccessProvider own = AccessProviders.initial(institution).providers().getFirst();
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
}

package ec.edu.mentora.tenant.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import ec.edu.mentora.tenant.domain.institution.CorrectionVerdict;
import ec.edu.mentora.tenant.domain.institution.Funding;
import ec.edu.mentora.tenant.domain.institution.Institution;
import ec.edu.mentora.tenant.domain.institution.InstitutionModule;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Classification;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Correction;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Location;
import ec.edu.mentora.tenant.domain.institution.InstitutionStatus;
import ec.edu.mentora.tenant.domain.institution.ModuleCatalogue;
import ec.edu.mentora.tenant.domain.institution.ModuleChange;
import ec.edu.mentora.tenant.domain.institution.ModuleRules.Reason;
import ec.edu.mentora.tenant.domain.institution.ModuleRules.Verdict;
import ec.edu.mentora.tenant.domain.institution.ModuleSwitched;
import ec.edu.mentora.tenant.domain.institution.TenantEvent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;

/** The modules and their outbox against a real PostgreSQL, with the restricted role. */
class JdbcModuleStoreIT {
  private static final TenantDatabase DATABASE = new TenantDatabase();
  private static final UUID ID = UUID.randomUUID();
  private static final Instant AT = Instant.parse("2026-12-11T10:00:00Z");
  private static JdbcInstitutionStore store;
  private static JdbcEventOutbox outbox;

  @BeforeAll
  static void startDatabase() {
    DATABASE.start();
    store = new JdbcInstitutionStore(DATABASE.application());
    outbox = new JdbcEventOutbox(DATABASE.application());
    store.install(
        new Institution(ID, InstitutionProfile.named("Colegio"), InstitutionStatus.ACTIVE),
        ModuleCatalogue.initial());
  }

  @AfterAll
  static void stopDatabase() {
    DATABASE.close();
  }

  private static Verdict switchModule(
      String code, boolean enabled, @Nullable UUID author, Instant at) {
    return store.switchModule(ID, new ModuleChange(code, enabled, author, at));
  }

  /** What the owner of the tables sees of the institution: the policies are forced for it too. */
  private static List<Map<String, Object>> rows(String sql) {
    InstitutionJdbc owner = DATABASE.owner();
    TenantContext.set(ID);
    try {
      return owner.run(ID, () -> owner.jdbc().queryForList(sql));
    } finally {
      TenantContext.clear();
    }
  }

  @Test
  void aModuleIsSavedWithItsHistoryAndItsEventTogether() {
    UUID author = UUID.randomUUID();

    assertThat(switchModule("MOD-05", false, author, AT).allowed()).isTrue();

    assertThat(store.modules(ID)).contains(new InstitutionModule("MOD-05", true, false));
    List<Map<String, Object>> history =
        rows(
            "select old_value, new_value, author_id from ten.institution_history"
                + " where subject = 'MODULE' and field = 'MOD-05'");
    assertThat(history).hasSize(1);
    assertThat(history.getFirst())
        .containsEntry("old_value", "true")
        .containsEntry("new_value", "false")
        .containsEntry("author_id", author);
    assertThat(
            rows(
                "select enabled, published_at from ten.event_outbox"
                    + " where module_code = 'MOD-05'"))
        .singleElement()
        .satisfies(
            row -> {
              assertThat(row).containsEntry("enabled", false);
              assertThat(row.get("published_at")).isNull();
            });
  }

  @Test
  void aChangeWithoutAnAuthorIsSavedToo() {
    assertThat(switchModule("MOD-06", false, null, AT).allowed()).isTrue();

    assertThat(
            rows(
                "select author_id from ten.institution_history"
                    + " where subject = 'MODULE' and field = 'MOD-06'"))
        .singleElement()
        .satisfies(row -> assertThat(row.get("author_id")).isNull());
  }

  @Test
  void aRejectedOrRepeatedChangeWritesNothing() {
    assertThat(switchModule("MOD-01", false, null, AT).reason()).isEqualTo(Reason.MANDATORY_MODULE);
    assertThat(switchModule("MOD-99", true, null, AT).reason()).isEqualTo(Reason.UNKNOWN_MODULE);
    assertThat(switchModule("MOD-08", true, null, AT).allowed()).isTrue();

    assertThat(
            rows(
                "select field from ten.institution_history where subject = 'MODULE'"
                    + " and field in ('MOD-01', 'MOD-99', 'MOD-08')"))
        .isEmpty();
    assertThat(
            rows(
                "select event_id from ten.event_outbox"
                    + " where module_code in ('MOD-01', 'MOD-99', 'MOD-08')"))
        .isEmpty();
  }

  @Test
  void pensionsWaitForAFundingThatChargesThem() {
    assertThat(switchModule("MOD-09", true, null, AT).reason())
        .isEqualTo(Reason.NOT_ALLOWED_FOR_FUNDING);

    assertThat(correctFunding(Funding.PARTICULAR)).isTrue();

    assertThat(switchModule("MOD-09", true, null, AT).allowed()).isTrue();
    assertThat(store.modules(ID)).contains(new InstitutionModule("MOD-09", true, true));
  }

  /** The store refuses by itself, whatever the caller saw before: this is what closes the race. */
  @Test
  void aFundingThatForbidsAModuleThatIsOnIsRefusedUnderTheLock() {
    assertThat(correctFunding(Funding.PARTICULAR)).isTrue();
    assertThat(switchModule("MOD-09", true, null, AT).allowed()).isTrue();

    assertThat(correctFunding(Funding.FISCAL)).isFalse();
    assertThat(store.find(ID).orElseThrow().profile().classification().funding())
        .isEqualTo(Funding.PARTICULAR);

    assertThat(switchModule("MOD-09", false, null, AT).allowed()).isTrue();
    assertThat(correctFunding(Funding.FISCAL)).isTrue();
  }

  /** Corrects only the funding, straight in the store, without the check of the use case. */
  private static boolean correctFunding(Funding funding) {
    Institution current = store.find(ID).orElseThrow();
    InstitutionProfile next =
        current
            .profile()
            .correctedWith(
                new Correction(
                    null, null, new Classification(funding, null), new Location(null, null)));
    return store.correct(current.withProfile(next), current.profile().changesTo(next), null, AT)
        == CorrectionVerdict.SAVED;
  }

  @Test
  void eventsAreDeliveredOldestFirstAndMarkedOnlyWhenTheDeliveryReturns() {
    switchModule("MOD-02", false, null, AT.plusSeconds(10));
    switchModule("MOD-02", true, null, AT.plusSeconds(20));

    assertThatThrownBy(
            () ->
                outbox.deliverNext(
                    ID,
                    event -> {
                      throw new ServiceUnavailableException("broker down");
                    }))
        .isInstanceOf(RuntimeException.class);

    List<TenantEvent> delivered = new ArrayList<>();
    while (outbox.deliverNext(ID, delivered::add)) {
      // Keeps delivering until nothing is pending.
    }
    assertThat(delivered)
        .filteredOn(ModuleSwitched.class::isInstance)
        .map(ModuleSwitched.class::cast)
        .filteredOn(event -> event.code().equals("MOD-02"))
        .extracting(ModuleSwitched::enabled)
        .containsExactly(false, true);
    assertThat(rows("select event_id from ten.event_outbox where published_at is null")).isEmpty();
  }

  @Test
  void theApplicationCannotChangeOrRemoveTheOutboxNorSeeAnotherInstitutions() {
    UUID other = UUID.randomUUID();
    InstitutionJdbc app = DATABASE.application();
    TenantContext.set(other);
    try {
      assertThat(
              app.run(
                  other,
                  () ->
                      app.jdbc()
                          .queryForObject("select count(*) from ten.event_outbox", Integer.class)))
          .isZero();
      assertThatThrownBy(
              () ->
                  app.run(
                      other, () -> app.jdbc().update("update ten.event_outbox set enabled = true")))
          .isInstanceOf(RuntimeException.class);
      assertThatThrownBy(
              () -> app.run(other, () -> app.jdbc().update("delete from ten.event_outbox")))
          .isInstanceOf(RuntimeException.class);
      assertThatThrownBy(
              () ->
                  app.run(
                      other,
                      () ->
                          app.jdbc()
                              .update(
                                  "insert into ten.event_outbox (tenant_id, event_id, event_type,"
                                      + " module_code, enabled, occurred_at)"
                                      + " values (?, ?, 'MODULE_SWITCHED', 'MOD-05', true, now())",
                                  ID,
                                  UUID.randomUUID())))
          .isInstanceOf(DataAccessException.class);
    } finally {
      TenantContext.clear();
    }
  }
}

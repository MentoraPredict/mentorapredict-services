package ec.edu.mentora.tenant.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.tenant.domain.institution.EducationModel;
import ec.edu.mentora.tenant.domain.institution.Funding;
import ec.edu.mentora.tenant.domain.institution.Institution;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Classification;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Correction;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Location;
import ec.edu.mentora.tenant.domain.institution.InstitutionStatus;
import ec.edu.mentora.tenant.domain.institution.ModuleCatalogue;
import ec.edu.mentora.tenant.domain.institution.OfferType;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;

/** The store against a real PostgreSQL, with the restricted role and row level security. */
class JdbcInstitutionStoreIT {
  private static final TenantDatabase DATABASE = new TenantDatabase();
  private static JdbcInstitutionStore store;
  private static final UUID ID = UUID.randomUUID();

  @BeforeAll
  static void startDatabase() {
    DATABASE.start();
    store = new JdbcInstitutionStore(DATABASE.application());
  }

  @AfterAll
  static void stopDatabase() {
    DATABASE.close();
  }

  @Test
  void theInstitutionIsInstalledOnceWithItsModulesAndCorrectedWithHistory() {
    assertThat(store.installedId()).isEmpty();

    store.install(
        new Institution(ID, InstitutionProfile.named("Colegio"), InstitutionStatus.ACTIVE),
        ModuleCatalogue.initial());

    assertThat(store.installedId()).contains(ID);
    assertThat(store.find(ID).orElseThrow().profile().name()).isEqualTo("Colegio");
    assertThat(store.modules(ID)).containsExactlyInAnyOrderElementsOf(ModuleCatalogue.initial());
    assertSecondInstallationIsRejected();

    Institution current = store.find(ID).orElseThrow();
    InstitutionProfile next =
        current
            .profile()
            .correctedWith(
                new Correction(
                    null,
                    "17H00001",
                    new Classification(
                        Funding.PARTICULAR,
                        null,
                        EducationModel.INTERCULTURAL_BILINGUE,
                        OfferType.EXTRAORDINARIA),
                    new Location(null, null)));
    UUID author = UUID.randomUUID();
    store.correct(
        current.withProfile(next),
        current.profile().changesTo(next),
        author,
        Instant.parse("2026-12-11T10:00:00Z"));

    Institution corrected = store.find(ID).orElseThrow();
    assertThat(corrected.profile().amie()).isEqualTo("17H00001");
    assertThat(corrected.profile().classification().funding()).isEqualTo(Funding.PARTICULAR);
    assertThat(corrected.profile().classification().educationModel())
        .isEqualTo(EducationModel.INTERCULTURAL_BILINGUE);
    assertThat(corrected.profile().classification().offerType())
        .isEqualTo(OfferType.EXTRAORDINARIA);
    assertHistory(author);
  }

  private static void assertSecondInstallationIsRejected() {
    assertThatThrownBy(
            () ->
                store.install(
                    new Institution(
                        UUID.randomUUID(),
                        InstitutionProfile.named("Otra"),
                        InstitutionStatus.ACTIVE),
                    ModuleCatalogue.initial()))
        .isInstanceOf(RuntimeException.class);
  }

  private static void assertHistory(UUID author) {
    InstitutionJdbc owner = DATABASE.owner();
    List<Map<String, Object>> history;
    // The policies are forced, so even the owner of the tables sees only its own institution.
    TenantContext.set(ID);
    try {
      history =
          owner.run(
              ID,
              () ->
                  owner
                      .jdbc()
                      .queryForList(
                          "select field, old_value, new_value, author_id"
                              + " from ten.institution_history order by field"));
    } finally {
      TenantContext.clear();
    }
    assertThat(history)
        .extracting(row -> row.get("field"))
        .containsExactly("amie", "educationModel", "funding", "offerType");
    assertThat(history.get(0))
        .containsEntry("new_value", "17H00001")
        .containsEntry("author_id", author);
    assertThat(history.get(0).get("old_value")).isNull();
  }

  @Test
  void theApplicationCannotChangeOrRemoveTheHistoryNorSeeAnotherInstitution() {
    UUID other = UUID.randomUUID();
    InstitutionJdbc app = DATABASE.application();

    TenantContext.set(other);
    try {
      assertThat(
              app.run(
                  other,
                  () ->
                      app.jdbc()
                          .queryForObject("select count(*) from ten.institution", Integer.class)))
          .isZero();
      assertThatThrownBy(
              () ->
                  app.run(
                      other,
                      () -> app.jdbc().update("delete from ten.institution_history where true")))
          .isInstanceOf(RuntimeException.class);
      assertThatThrownBy(
              () ->
                  app.run(
                      other,
                      () ->
                          app.jdbc()
                              .update(
                                  "insert into ten.institution (tenant_id, name, status)"
                                      + " values (?, 'x', 'ACTIVE')",
                                  ID)))
          .isInstanceOf(DataAccessException.class);
    } finally {
      TenantContext.clear();
    }
  }
}

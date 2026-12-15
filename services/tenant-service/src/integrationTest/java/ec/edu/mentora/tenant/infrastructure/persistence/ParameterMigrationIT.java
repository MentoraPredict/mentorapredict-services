package ec.edu.mentora.tenant.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.tenant.domain.parameter.GradingPeriods;
import ec.edu.mentora.tenant.domain.parameter.ParameterCatalogue;
import ec.edu.mentora.tenant.domain.parameter.ParameterCode;
import ec.edu.mentora.tenant.domain.parameter.PeriodType;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** An institution installed before V7 gets the initial value when the migration runs. */
class ParameterMigrationIT {

  @Test
  void anInstitutionThatExistedBeforeTheTableGetsTheInitialValue() {
    UUID id = UUID.randomUUID();
    try (TenantDatabase database = new TenantDatabase()) {
      database.startUpTo("6");
      InstitutionJdbc owner = database.owner();
      TenantContext.set(id);
      try {
        owner.run(
            id,
            () -> {
              owner.jdbc().update("insert into ten.installation (institution_id) values (?)", id);
              return owner
                  .jdbc()
                  .update(
                      "insert into ten.institution (tenant_id, name, status)"
                          + " values (?, 'Colegio', 'ACTIVE')",
                      id);
            });
      } finally {
        TenantContext.clear();
      }

      database.migrate();

      var all =
          new JdbcParameterStore(database.application())
              .history(id, ParameterCode.GRADING_PERIODS)
              .all();
      assertThat(all).hasSize(1);
      assertThat(all.getFirst().version().validFrom()).isEqualTo(ParameterCatalogue.ORIGIN);
      assertThat(all.getFirst().version().value())
          .isEqualTo(new GradingPeriods(3, PeriodType.TRIMESTRAL));
    }
  }
}

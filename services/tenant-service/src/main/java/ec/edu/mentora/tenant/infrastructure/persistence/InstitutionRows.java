package ec.edu.mentora.tenant.infrastructure.persistence;

import ec.edu.mentora.tenant.domain.institution.Area;
import ec.edu.mentora.tenant.domain.institution.EducationModel;
import ec.edu.mentora.tenant.domain.institution.Funding;
import ec.edu.mentora.tenant.domain.institution.Institution;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Classification;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Location;
import ec.edu.mentora.tenant.domain.institution.InstitutionStatus;
import ec.edu.mentora.tenant.domain.institution.OfferType;
import ec.edu.mentora.tenant.domain.institution.Regime;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Reads the institution from its row. */
final class InstitutionRows {
  private InstitutionRows() {}

  static Institution institution(ResultSet row, int number) throws SQLException {
    return new Institution(
        row.getObject("tenant_id", UUID.class),
        new InstitutionProfile(
            row.getString("name"),
            row.getString("amie"),
            new Classification(
                JdbcInstitutionStore.parse(Funding.class, row.getString("funding")),
                JdbcInstitutionStore.parse(Regime.class, row.getString("regime")),
                JdbcInstitutionStore.parse(EducationModel.class, row.getString("education_model")),
                JdbcInstitutionStore.parse(OfferType.class, row.getString("offer_type"))),
            new Location(
                row.getString("district"),
                JdbcInstitutionStore.parse(Area.class, row.getString("area")))),
        InstitutionStatus.valueOf(row.getString("status")),
        instant(row.getTimestamp("registered_at")));
  }

  private static @Nullable Instant instant(@Nullable Timestamp value) {
    return value == null ? null : value.toInstant();
  }
}

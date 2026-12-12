package ec.edu.mentora.tenant.infrastructure.persistence;

import ec.edu.mentora.tenant.domain.parameter.GradingPeriods;
import ec.edu.mentora.tenant.domain.parameter.ParameterCode;
import ec.edu.mentora.tenant.domain.parameter.ParameterHistory;
import ec.edu.mentora.tenant.domain.parameter.ParameterValue;
import ec.edu.mentora.tenant.domain.parameter.ParameterVersion;
import ec.edu.mentora.tenant.domain.parameter.PeriodType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The statements on {@code ten.parameter_version}, for the code that already runs in a transaction
 * of the institution. A parameter with a new kind of value adds its case to {@link #json} and to
 * {@link #value}.
 */
final class ParameterRows {
  private ParameterRows() {}

  /** Adds a version. */
  static void insert(InstitutionJdbc db, UUID institutionId, ParameterVersion version) {
    db.jdbc()
        .update(
            "insert into ten.parameter_version (tenant_id, code, valid_from, value, author_id,"
                + " created_at, supporting_document) values (?, ?, ?, ?::jsonb, ?, ?, ?)",
            institutionId,
            version.code().name(),
            version.validFrom(),
            json(version.value()),
            version.authorId(),
            Timestamp.from(version.createdAt()),
            version.supportingDocument());
  }

  /** Reads the versions of a parameter. */
  static ParameterHistory read(InstitutionJdbc db, UUID institutionId, ParameterCode code) {
    List<ParameterVersion> versions =
        db.jdbc()
            .query(
                "select valid_from, value ->> 'count' as period_count,"
                    + " value ->> 'type' as period_type, author_id, created_at,"
                    + " supporting_document from ten.parameter_version"
                    + " where tenant_id = ? and code = ? order by valid_from",
                (row, number) -> version(code, row),
                institutionId,
                code.name());
    return new ParameterHistory(code, versions);
  }

  private static ParameterVersion version(ParameterCode code, ResultSet row) throws SQLException {
    return new ParameterVersion(
        code,
        value(code, row),
        row.getObject("valid_from", LocalDate.class),
        row.getObject("author_id", UUID.class),
        row.getTimestamp("created_at").toInstant(),
        row.getString("supporting_document"));
  }

  /** The JSON of a value. Only numbers and names of constants go in, so nothing needs escaping. */
  private static String json(ParameterValue value) {
    return switch (value) {
      case GradingPeriods periods ->
          "{\"count\": %d, \"type\": \"%s\"}".formatted(periods.count(), periods.type().name());
    };
  }

  private static ParameterValue value(ParameterCode code, ResultSet row) throws SQLException {
    return switch (code) {
      case GRADING_PERIODS ->
          new GradingPeriods(
              Integer.parseInt(text(row, "period_count")),
              PeriodType.valueOf(text(row, "period_type")));
    };
  }

  private static String text(ResultSet row, String column) throws SQLException {
    @Nullable String value = row.getString(column);
    if (value == null) {
      throw new IllegalStateException("A stored parameter has no " + column);
    }
    return value;
  }
}

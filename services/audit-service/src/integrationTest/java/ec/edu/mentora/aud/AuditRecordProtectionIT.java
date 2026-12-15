package ec.edu.mentora.aud;

import static ec.edu.mentora.aud.AuditDatabase.application;
import static ec.edu.mentora.aud.AuditDatabase.insert;
import static ec.edu.mentora.aud.AuditDatabase.owner;
import static ec.edu.mentora.aud.AuditDatabase.scalar;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.aud.AuditDatabase.Row;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What protects the record table on real PostgreSQL: the limits of the application role, the
 * refusal to change or remove records, and the constraints of the columns.
 */
class AuditRecordProtectionIT {
  private static final List<String> CHANGES =
      List.of(
          "update aud.audit_record set purpose = 'OTHER'",
          "delete from aud.audit_record",
          "truncate aud.audit_record");

  private final UUID tenant = UUID.randomUUID();

  @BeforeAll
  static void migrate() {
    AuditDatabase.start();
  }

  @Test
  void applicationRoleCannotCreateObjectsBypassRlsOrTouchTheChainHead() throws SQLException {
    try (Connection connection = application(tenant);
        Statement statement = connection.createStatement()) {
      assertThat(
              scalar(
                  statement,
                  "select rolsuper or rolbypassrls from pg_roles where rolname = current_user"))
          .isEqualTo("f");
      assertThat(scalar(statement, "select has_schema_privilege('aud', 'CREATE')")).isEqualTo("f");
      assertThat(
              scalar(statement, "select has_table_privilege('aud.audit_record', 'UPDATE,DELETE')"))
          .isEqualTo("f");
      assertThat(scalar(statement, "select has_table_privilege('aud.chain_head', 'SELECT')"))
          .isEqualTo("f");
    }
  }

  @Test
  void theApplicationRoleCannotUpdateDeleteOrTruncate() throws SQLException {
    try (Connection connection = application(tenant);
        Statement statement = connection.createStatement()) {
      insert(connection, tenant, UUID.randomUUID(), 1);
      for (String sql : CHANGES) {
        assertThatThrownBy(() -> statement.execute(sql))
            .isInstanceOfSatisfying(
                SQLException.class, error -> assertThat(error.getSQLState()).isEqualTo("42501"));
      }
    }
  }

  @Test
  void theDatabaseRefusesUpdateDeleteAndTruncateEvenToTheOwner() throws SQLException {
    try (Connection app = application(tenant)) {
      insert(app, tenant, UUID.randomUUID(), 1);
    }
    try (Connection owner = owner(tenant);
        Statement statement = owner.createStatement()) {
      for (String sql : CHANGES) {
        assertThatThrownBy(() -> statement.execute(sql))
            .isInstanceOfSatisfying(
                SQLException.class, error -> assertThat(error.getSQLState()).isEqualTo("AUD01"));
      }
    }
  }

  @Test
  void aRecordAlteredBehindTheTriggersNoLongerMatchesItsHash() throws SQLException {
    UUID isolated = UUID.randomUUID();
    try (Connection app = application(isolated)) {
      insert(app, isolated, UUID.randomUUID(), 1);
    }
    try (Connection owner = owner(isolated);
        Statement statement = owner.createStatement()) {
      // Whoever owns the table can switch the trigger off. The chain is what exposes the change.
      statement.execute("alter table aud.audit_record disable trigger refuse_update_delete");
      try {
        statement.execute("update aud.audit_record set result = 'DENIED'");
        assertThat(
                scalar(
                    statement,
                    "select count(*) from aud.audit_record r where hash <> aud.record_hash(r)"))
            .isEqualTo("1");
      } finally {
        statement.execute("alter table aud.audit_record enable trigger refuse_update_delete");
      }
    }
  }

  @Test
  void theColumnsRefuseInconsistentRecords() throws SQLException {
    UUID actor = UUID.randomUUID();
    String reported = "REPORTED";
    // A reported record needs its producer sequence.
    refuses(
        new Row("ACCESS", reported, "people-service", null, "USER", actor, "STUDENT"),
        "sequence_of_reported");
    // The system has no actor; anyone else has one.
    refuses(
        new Row("ACCESS", reported, "people-service", 1L, "SYSTEM", actor, "STUDENT"),
        "actor_present");
    // Codes cannot hold the character that separates the fields of the hash.
    refuses(
        new Row("ACCESS", reported, "people-service", 1L, "USER", actor, "STU\u001fDENT"),
        "code_format");
    refuses(
        new Row("READ", reported, "people-service", 1L, "USER", actor, "STUDENT"), "kind_values");
  }

  private void refuses(Row row, String constraint) throws SQLException {
    try (Connection connection = application(tenant)) {
      assertThatThrownBy(() -> insert(connection, tenant, UUID.randomUUID(), row))
          .hasMessageContaining(constraint);
    }
  }
}

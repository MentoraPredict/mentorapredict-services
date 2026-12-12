package ec.edu.mentora.aud;

import static ec.edu.mentora.aud.AuditDatabase.application;
import static ec.edu.mentora.aud.AuditDatabase.count;
import static ec.edu.mentora.aud.AuditDatabase.insert;
import static ec.edu.mentora.aud.AuditDatabase.scalar;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The chain of the record table on real PostgreSQL: numbers, hashes, duplicates, isolation between
 * institutions and concurrent writers.
 */
class AuditRecordChainIT {
  private final UUID tenant = UUID.randomUUID();
  private final UUID otherTenant = UUID.randomUUID();

  @BeforeAll
  static void migrate() {
    AuditDatabase.start();
  }

  @Test
  void recordsAreChainedFromOneAndEveryHashCanBeRecomputed() throws SQLException {
    try (Connection connection = application(tenant)) {
      for (int i = 1; i <= 3; i++) {
        assertThat(insert(connection, tenant, UUID.randomUUID(), i)).isEqualTo(1);
      }
      try (Statement statement = connection.createStatement();
          ResultSet rows =
              statement.executeQuery(
                  "select number, encode(previous_hash, 'hex') as previous_hash,"
                      + " encode(hash, 'hex') as hash,"
                      + " encode(aud.record_hash(r), 'hex') as recomputed"
                      + " from aud.audit_record r order by number")) {
        String previous = "0".repeat(64);
        long expectedNumber = 1;
        while (rows.next()) {
          assertThat(rows.getLong("number")).isEqualTo(expectedNumber++);
          assertThat(rows.getString("previous_hash")).isEqualTo(previous);
          assertThat(rows.getString("hash")).isEqualTo(rows.getString("recomputed"));
          previous = rows.getString("hash");
        }
        assertThat(expectedNumber).isEqualTo(4);
      }
    }
  }

  @Test
  void theCallerCannotChooseNumberHashOrRecordingTime() throws SQLException {
    String forged = "ab".repeat(32);
    try (Connection connection = application(otherTenant);
        PreparedStatement forgedInsert =
            connection.prepareStatement(
                "insert into aud.audit_record (tenant_id, number, id, kind, origin, producer,"
                    + " producer_sequence, actor_type, actor_id, resource_type, resource_id,"
                    + " purpose, result, occurred_at, recorded_at, previous_hash, hash)"
                    + " values (?, 99, ?, 'ACCESS', 'REPORTED', 'people-service', 1, 'USER', ?,"
                    + " 'STUDENT', ?, 'READ_PROFILE', 'ALLOWED', now(), '2000-01-01',"
                    + " decode(?, 'hex'), decode(?, 'hex'))")) {
      forgedInsert.setObject(1, otherTenant);
      forgedInsert.setObject(2, UUID.randomUUID());
      forgedInsert.setObject(3, UUID.randomUUID());
      forgedInsert.setObject(4, UUID.randomUUID());
      forgedInsert.setString(5, forged);
      forgedInsert.setString(6, forged);
      assertThat(forgedInsert.executeUpdate()).isEqualTo(1);
      try (Statement statement = connection.createStatement();
          ResultSet row =
              statement.executeQuery(
                  "select number, encode(previous_hash, 'hex'), recorded_at > '2020-01-01'"
                      + " from aud.audit_record")) {
        assertThat(row.next()).isTrue();
        assertThat(row.getLong(1)).isEqualTo(1);
        assertThat(row.getString(2)).isEqualTo("0".repeat(64));
        assertThat(row.getBoolean(3)).isTrue();
      }
    }
  }

  @Test
  void aRepeatedEventIsNotStoredAgainAndDoesNotLeaveAGapInTheChain() throws SQLException {
    UUID eventId = UUID.randomUUID();
    try (Connection connection = application(tenant)) {
      long before = count(connection);
      assertThat(insert(connection, tenant, eventId, 1)).isEqualTo(1);
      assertThat(insert(connection, tenant, eventId, 1)).isZero();
      assertThat(insert(connection, tenant, UUID.randomUUID(), 2)).isEqualTo(1);
      assertThat(count(connection)).isEqualTo(before + 2);
      try (Statement statement = connection.createStatement()) {
        assertThat(scalar(statement, "select max(number) - count(*) from aud.audit_record"))
            .isEqualTo("0");
      }
    }
  }

  @Test
  void chainsOfDifferentInstitutionsAreIndependentAndIsolated() throws SQLException {
    UUID first = UUID.randomUUID();
    UUID second = UUID.randomUUID();
    try (Connection a = application(first);
        Connection b = application(second)) {
      insert(a, first, UUID.randomUUID(), 1);
      insert(b, second, UUID.randomUUID(), 1);
      assertThat(count(a)).isEqualTo(1);
      assertThat(count(b)).isEqualTo(1);
      // A record for another institution is refused by row-level security, not just hidden.
      assertThatThrownBy(() -> insert(a, second, UUID.randomUUID(), 2))
          .isInstanceOf(SQLException.class)
          .hasMessageContaining("row-level security");
    }
  }

  @Test
  void withoutAnInstitutionInTheSessionNothingIsReadOrWritten() throws SQLException {
    try (Connection connection = application(null)) {
      assertThat(count(connection)).isZero();
      assertThatThrownBy(() -> insert(connection, tenant, UUID.randomUUID(), 1))
          .isInstanceOf(SQLException.class)
          .hasMessageContaining("row-level security");
    }
  }

  @Test
  void concurrentWritersOfOneChainNeverSkipOrRepeatANumber() throws Exception {
    UUID busy = UUID.randomUUID();
    int writers = 6;
    int recordsEach = 10;
    writeConcurrently(busy, writers, recordsEach);
    try (Connection connection = application(busy);
        Statement statement = connection.createStatement()) {
      assertThat(
              scalar(
                  statement,
                  "select count(*) || '/' || min(number) || '/' || max(number)"
                      + " from aud.audit_record"))
          .isEqualTo(writers * recordsEach + "/1/" + writers * recordsEach);
      assertThat(
              scalar(
                  statement,
                  "select count(*) from aud.audit_record r where hash <> aud.record_hash(r)"))
          .isEqualTo("0");
      assertThat(
              scalar(
                  statement,
                  "select count(*) from aud.audit_record r join aud.audit_record p"
                      + " on p.number = r.number - 1 where r.previous_hash <> p.hash"))
          .isEqualTo("0");
    }
  }

  private static void writeConcurrently(UUID institution, int writers, int recordsEach)
      throws Exception {
    ExecutorService pool = Executors.newFixedThreadPool(writers);
    try {
      List<Future<?>> jobs = new ArrayList<>();
      for (int writer = 0; writer < writers; writer++) {
        long first = (long) writer * recordsEach;
        jobs.add(
            pool.submit(
                () -> {
                  try (Connection connection = application(institution)) {
                    for (int i = 1; i <= recordsEach; i++) {
                      insert(connection, institution, UUID.randomUUID(), first + i);
                    }
                  }
                  return null;
                }));
      }
      for (Future<?> job : jobs) {
        job.get();
      }
    } finally {
      pool.shutdown();
    }
  }
}

package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.platform.tenant.TenantContext;
import java.nio.file.Path;
import java.util.Objects;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/** PostgreSQL fixture with the service's restricted roles and migrations. */
public final class InvitationDatabase implements AutoCloseable {
  private final PostgreSQLContainer postgres =
      new PostgreSQLContainer("postgres:17-alpine")
          .withDatabaseName("identity")
          .withCopyFileToContainer(
              MountableFile.forHostPath(
                  Path.of("../../infra/local/identity-postgres/01-roles.sql")),
              "/docker-entrypoint-initdb.d/01-roles.sql");

  public void start() {
    startAt("latest");
  }

  /** Starts the database without a schema, as a new installation finds it. */
  public void startEmpty() {
    postgres.start();
  }

  public String url() {
    return postgres.getJdbcUrl();
  }

  /** Starts the database with the schema as it was at that migration. */
  public void startAt(String version) {
    postgres.start();
    migrateTo(version);
  }

  public void migrateTo(String version) {
    Flyway.configure()
        .dataSource(postgres.getJdbcUrl(), "idn_migrator", "idn_migrator")
        .locations("classpath:db/migration")
        .target(version)
        .load()
        .migrate();
  }

  public InstitutionJdbc jdbc() {
    return connectedAs("idn_app");
  }

  /** The role that owns the tables, for what the application may not do. */
  InstitutionJdbc owner() {
    return connectedAs("idn_migrator");
  }

  private InstitutionJdbc connectedAs(String role) {
    var source = new DriverManagerDataSource(postgres.getJdbcUrl(), role, role);
    return new InstitutionJdbc(source, new DataSourceTransactionManager(source));
  }

  public void seed(InstitutionJdbc db, UUID tenant, UUID person, UUID account) {
    TenantContext.set(tenant);
    try {
      db.run(
          tenant,
          () -> {
            db.jdbc().update("insert into idn.known_people values (?, ?, 1, true)", tenant, person);
            db.jdbc()
                .update(
                    "insert into idn.institution_users values (?, ?, ?)", tenant, person, account);
            db.jdbc()
                .update(
                    "insert into idn.account_outbox (tenant_id, person_id, event_id, account_id, published_at) values (?, ?, ?, ?, CURRENT_TIMESTAMP)",
                    tenant,
                    person,
                    UUID.randomUUID(),
                    account);
            db.jdbc()
                .update(
                    "insert into idn.account_invitations (tenant_id, person_id) values (?, ?)",
                    tenant,
                    person);
            return true;
          });
    } finally {
      TenantContext.clear();
    }
  }

  public boolean published(InstitutionJdbc db, UUID tenant, UUID person) {
    TenantContext.set(tenant);
    try {
      return db.run(
          tenant,
          () ->
              Boolean.TRUE.equals(
                  db.jdbc()
                      .queryForObject(
                          "select published_at is not null from idn.account_invitations where tenant_id = ? and person_id = ?",
                          Boolean.class,
                          tenant,
                          person)));
    } finally {
      TenantContext.clear();
    }
  }

  public UUID eventId(InstitutionJdbc db, UUID tenant, UUID person) {
    TenantContext.set(tenant);
    try {
      return db.run(
          tenant,
          () ->
              Objects.requireNonNull(
                  db.jdbc()
                      .queryForObject(
                          "select event_id from idn.account_invitations where tenant_id = ? and person_id = ?",
                          UUID.class,
                          tenant,
                          person)));
    } finally {
      TenantContext.clear();
    }
  }

  @Override
  public void close() {
    postgres.stop();
  }
}

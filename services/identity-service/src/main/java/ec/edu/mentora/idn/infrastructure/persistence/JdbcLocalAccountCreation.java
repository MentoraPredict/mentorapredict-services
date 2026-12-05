package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.account.CreateLocalAccount;
import ec.edu.mentora.idn.application.account.TemporaryCredentials;
import javax.sql.DataSource;
import org.springframework.transaction.PlatformTransactionManager;

/** Builds the creation of local accounts over PostgreSQL. */
public final class JdbcLocalAccountCreation {
  private JdbcLocalAccountCreation() {}

  public static CreateLocalAccount create(
      DataSource dataSource, PlatformTransactionManager manager, TemporaryCredentials temporary) {
    InstitutionJdbc db = new InstitutionJdbc(dataSource, manager);
    return new CreateLocalAccount(
        new JdbcPersonProjection(db), new JdbcLocalAccountStore(db), temporary);
  }
}

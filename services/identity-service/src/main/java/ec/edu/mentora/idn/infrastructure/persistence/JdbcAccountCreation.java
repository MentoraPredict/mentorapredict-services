package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.account.CreateAccount;
import ec.edu.mentora.idn.infrastructure.keycloak.KeycloakAccountProvisioning;
import ec.edu.mentora.idn.infrastructure.keycloak.KeycloakSettings;
import javax.sql.DataSource;
import org.springframework.transaction.PlatformTransactionManager;

public final class JdbcAccountCreation {
  private JdbcAccountCreation() {}

  public static CreateAccount create(
      DataSource dataSource, PlatformTransactionManager manager, KeycloakSettings keycloak) {
    InstitutionJdbc db = new InstitutionJdbc(dataSource, manager);
    return new CreateAccount(
        new JdbcPersonProjection(db),
        new KeycloakAccountProvisioning(keycloak),
        new JdbcAccountCreationStore(db, dataSource, manager));
  }
}

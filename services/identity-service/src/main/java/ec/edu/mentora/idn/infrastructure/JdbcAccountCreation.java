package ec.edu.mentora.idn.infrastructure;

import ec.edu.mentora.idn.application.CreateAccount;
import ec.edu.mentora.idn.infrastructure.keycloak.KeycloakAccountProvisioning;
import ec.edu.mentora.idn.infrastructure.keycloak.KeycloakSettings;
import javax.sql.DataSource;
import org.springframework.transaction.PlatformTransactionManager;

final class JdbcAccountCreation {
  private JdbcAccountCreation() {}

  static CreateAccount create(
      DataSource dataSource, PlatformTransactionManager manager, KeycloakSettings keycloak) {
    InstitutionJdbc db = new InstitutionJdbc(dataSource, manager);
    return new CreateAccount(
        new JdbcPersonProjection(db),
        new KeycloakAccountProvisioning(keycloak),
        new JdbcAccountCreationStore(db, dataSource, manager));
  }
}

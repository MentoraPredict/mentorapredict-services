package ec.edu.mentora.idn;

import ec.edu.mentora.idn.infrastructure.persistence.JdbcAccountLinkRepository;
import javax.sql.DataSource;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

/** Adapters under test. The service does not wire them yet. */
@TestConfiguration(proxyBeanMethods = false)
class IdentityTestBeans {

  @Bean
  JdbcAccountLinkRepository accountLinks(
      DataSource dataSource, PlatformTransactionManager transactionManager) {
    return new JdbcAccountLinkRepository(dataSource, transactionManager);
  }

  @Bean
  TenantDatabase tenantDatabase(JdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
    return new TenantDatabase(jdbc, transactionManager);
  }
}

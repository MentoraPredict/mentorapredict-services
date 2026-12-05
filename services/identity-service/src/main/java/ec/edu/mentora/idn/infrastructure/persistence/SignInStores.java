package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.account.LocalCredentialStorePort;
import ec.edu.mentora.idn.application.port.out.account.SignInRecordPort;
import ec.edu.mentora.idn.application.port.out.session.UserSessionStorePort;
import java.lang.reflect.Proxy;
import java.util.Objects;
import javax.sql.DataSource;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.PlatformTransactionManager;

/** The stores of passwords, sessions and their audit, which share one transaction. */
// It builds the three stores, with or without a database.
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
public record SignInStores(
    LocalCredentialStorePort credentials, UserSessionStorePort sessions, SignInRecordPort records) {

  public SignInStores {
    Objects.requireNonNull(credentials, "credentials");
    Objects.requireNonNull(sessions, "sessions");
    Objects.requireNonNull(records, "records");
  }

  /** Over PostgreSQL; without a database every operation reports it is down. */
  public static SignInStores of(
      @Nullable DataSource dataSource, @Nullable PlatformTransactionManager manager) {
    if (dataSource == null || manager == null) {
      return new SignInStores(
          unavailable(LocalCredentialStorePort.class),
          unavailable(UserSessionStorePort.class),
          unavailable(SignInRecordPort.class));
    }
    InstitutionJdbc db = new InstitutionJdbc(dataSource, manager);
    return new SignInStores(
        new JdbcLocalCredentialStore(db), new JdbcUserSessionStore(db), new JdbcSignInRecords(db));
  }

  private static <T> T unavailable(Class<T> port) {
    return port.cast(
        Proxy.newProxyInstance(
            port.getClassLoader(),
            new Class<?>[] {port},
            (proxy, method, arguments) -> {
              throw new IllegalStateException("Institution storage is unavailable");
            }));
  }
}

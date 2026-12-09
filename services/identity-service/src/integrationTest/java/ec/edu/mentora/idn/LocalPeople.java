package ec.edu.mentora.idn;

import ec.edu.mentora.idn.application.port.in.access.AddAccessProviderUseCase;
import ec.edu.mentora.idn.application.port.in.access.ConfigureAccessProvidersUseCase;
import ec.edu.mentora.idn.application.port.in.access.ReadAccessProvidersUseCase;
import ec.edu.mentora.idn.application.port.in.account.CreateLocalAccountResult;
import ec.edu.mentora.idn.application.port.in.account.CreateLocalAccountUseCase;
import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.idn.domain.access.AccessProvider;
import ec.edu.mentora.idn.domain.access.AccessProviderChange;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.access.ProviderSetting;
import ec.edu.mentora.idn.domain.account.PersonName;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.JdbcTemplate;

/** Test support: the institution of the installation, its local method and its people. */
@TestComponent
// It prepares the data through the use cases an administrator reaches.
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
class LocalPeople {
  @Autowired private ReadInstallationUseCase installation;
  @Autowired private ReadAccessProvidersUseCase providers;
  @Autowired private AddAccessProviderUseCase addition;
  @Autowired private ConfigureAccessProvidersUseCase configuration;
  @Autowired private CreateLocalAccountUseCase accounts;
  @Autowired private TenantDatabase database;
  @Autowired private JdbcTemplate jdbc;

  UUID institution() {
    return installation.institutionId();
  }

  /** The identifier of the local accounts, which end up offered or not as asked. */
  UUID localMethod(boolean offered) {
    return asInstitution(
        () -> {
          if (local().isEmpty()) {
            addition.execute(institution(), ProviderKind.LOCAL, "Cuentas locales");
          }
          UUID method = local().getFirst().id();
          List<ProviderSetting> settings =
              providers.execute(institution()).stream()
                  .map(view -> view.provider())
                  .map(
                      provider ->
                          new ProviderSetting(
                              provider.id(), provider.id().equals(method) ? offered : true))
                  .toList();
          configuration.execute(institution(), new AccessProviderChange(settings, true));
          return method;
        });
  }

  /** A new local account, with its temporary password. */
  CreateLocalAccountResult.Issued newAccount() {
    UUID person = UUID.randomUUID();
    database.asTenant(
        institution(),
        () ->
            jdbc.update(
                "insert into idn.known_people values (?, ?, 1, true)", institution(), person));
    return asInstitution(
        () ->
            Objects.requireNonNull(
                accounts
                    .execute(institution(), person, new PersonName("María", "José", "Pérez"))
                    .issued()));
  }

  <T> T asInstitution(Supplier<T> action) {
    return database.withTenantContext(institution(), action);
  }

  /** Reads one value as the institution sees the database. */
  String read(String query, Object value) {
    return database.asTenant(institution(), () -> jdbc.queryForObject(query, String.class, value));
  }

  private List<AccessProvider> local() {
    return providers.execute(institution()).stream()
        .map(view -> view.provider())
        .filter(provider -> provider.kind() == ProviderKind.LOCAL)
        .toList();
  }
}

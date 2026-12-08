package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.provider.KeycloakConfigurationStorePort;
import ec.edu.mentora.idn.application.port.out.provider.StoredKeycloakConfiguration;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.idn.domain.access.KeycloakConnection;
import java.net.URI;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Tenant-isolated storage for Keycloak settings and the encrypted client secret. */
@Component
final class JdbcKeycloakConfigurationStore implements KeycloakConfigurationStorePort {
  private final InstitutionJdbc db;

  JdbcKeycloakConfigurationStore(InstitutionJdbc db) {
    this.db = db;
  }

  @Override
  public Optional<StoredKeycloakConfiguration> find(UUID institutionId) {
    return db.run(
        institutionId,
        () ->
            db
                .jdbc()
                .query(
                    "select base_url, public_url, realm, client_id, protected_secret "
                        + "from idn.keycloak_configuration where tenant_id = ?",
                    (row, index) ->
                        new StoredKeycloakConfiguration(
                            new KeycloakConnection(
                                URI.create(row.getString(1)),
                                URI.create(row.getString(2)),
                                row.getString(3),
                                row.getString(4)),
                            row.getString(5)),
                    institutionId)
                .stream()
                .findFirst());
  }

  @Override
  public void save(UUID institutionId, StoredKeycloakConfiguration configuration) {
    KeycloakConnection connection = configuration.connection();
    db.run(
        institutionId,
        () -> {
          db.jdbc()
              .update(
                  """
                  insert into idn.keycloak_configuration
                      (tenant_id, base_url, public_url, realm, client_id, protected_secret)
                  values (?, ?, ?, ?, ?, ?)
                  on conflict (tenant_id) do update set base_url = excluded.base_url,
                    public_url = excluded.public_url, realm = excluded.realm,
                    client_id = excluded.client_id, protected_secret = excluded.protected_secret
                  """,
                  institutionId,
                  connection.baseUrl().toString(),
                  connection.publicUrl().toString(),
                  connection.realm(),
                  connection.clientId(),
                  configuration.protectedSecret());
          return Boolean.TRUE;
        });
  }

  @Override
  public void discard(UUID institutionId) {
    db.run(
        institutionId,
        () ->
            db.jdbc()
                .update(
                    "delete from idn.keycloak_configuration where tenant_id = ?", institutionId));
  }

  /** Only Keycloak providers: the default one exists even if the institution saved none. */
  @Override
  public Set<String> linkedSubjects(UUID institutionId) {
    return db.run(
        institutionId,
        () ->
            Set.copyOf(
                db.jdbc()
                    .queryForList(
                        """
                        select subject from idn.external_identities
                        where tenant_id = ?
                          and (provider_id = ? or provider_id in (
                                select provider_id from idn.access_providers
                                where tenant_id = ? and kind = 'KEYCLOAK'))
                        """,
                        String.class,
                        institutionId,
                        AccessProviders.ownAccountsId(institutionId),
                        institutionId)));
  }
}

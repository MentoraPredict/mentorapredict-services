package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.account.UserDirectoryStorePort;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.account.DirectoryUser;
import ec.edu.mentora.idn.domain.account.DirectoryUser.Profile;
import ec.edu.mentora.idn.domain.history.HistoryRecord;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/** The users of one institution, isolated by row-level security. */
@Component
final class JdbcUserDirectoryStore implements UserDirectoryStorePort {

  private static final String USERS =
      """
      select u.user_id, coalesce(a.username, p.username) as username,
             p.first_name, p.second_name, p.surname, p.picture,
             case
               when a.user_id is not null then 'LOCAL'
               else coalesce((
                 select ap.kind from idn.external_identities e
                 join idn.access_providers ap
                   on ap.tenant_id = e.tenant_id and ap.provider_id = e.provider_id
                 where e.tenant_id = u.tenant_id and e.user_id = u.user_id
                 order by ap.sort_order limit 1), 'KEYCLOAK')
             end as method,
             coalesce(k.registered, true) as active,
             array(select r.role from idn.user_roles r
                   where r.tenant_id = u.tenant_id and r.user_id = u.user_id
                   order by r.role) as roles
      from idn.institution_users u
      left join idn.local_accounts a on a.tenant_id = u.tenant_id and a.user_id = u.user_id
      left join idn.user_profiles p on p.tenant_id = u.tenant_id and p.user_id = u.user_id
      left join idn.known_people k on k.tenant_id = u.tenant_id and k.person_id = u.person_id
      where u.tenant_id = ?
      """;

  private final InstitutionJdbc db;
  private final HistoryStatements history;

  JdbcUserDirectoryStore(InstitutionJdbc db, HistoryStatements history) {
    this.db = db;
    this.history = history;
  }

  @Override
  public List<DirectoryUser> findAll(UUID institutionId) {
    return db.run(
        institutionId,
        () ->
            db.jdbc()
                .query(
                    USERS + "order by lower(p.surname), lower(p.first_name), username, u.user_id",
                    (row, index) -> user(row),
                    institutionId));
  }

  @Override
  public Optional<DirectoryUser> find(UUID institutionId, UUID userId) {
    return db.run(
        institutionId,
        () ->
            db
                .jdbc()
                .query(
                    USERS + "and u.user_id = ?", (row, index) -> user(row), institutionId, userId)
                .stream()
                .findFirst());
  }

  @Override
  public void save(UUID institutionId, UUID userId, Profile profile, HistoryRecord record) {
    db.run(
        institutionId,
        () -> {
          db.jdbc()
              .update(
                  """
                  insert into idn.user_profiles
                    (tenant_id, user_id, first_name, second_name, surname, picture)
                  values (?, ?, ?, ?, ?, ?)
                  on conflict (tenant_id, user_id) do update set
                    first_name = excluded.first_name, second_name = excluded.second_name,
                    surname = excluded.surname, picture = excluded.picture
                  """,
                  institutionId,
                  userId,
                  profile.firstName(),
                  profile.secondName(),
                  profile.surname(),
                  profile.picture());
          history.append(institutionId, record);
          return Boolean.TRUE;
        });
  }

  private static DirectoryUser user(ResultSet row) throws SQLException {
    return new DirectoryUser(
        row.getObject("user_id", UUID.class),
        row.getString("username"),
        new Profile(
            row.getString("first_name"),
            row.getString("second_name"),
            row.getString("surname"),
            row.getString("picture")),
        ProviderKind.valueOf(row.getString("method")),
        row.getBoolean("active"),
        texts(row.getArray("roles")));
  }

  private static List<String> texts(java.sql.@Nullable Array array) throws SQLException {
    return array == null ? List.of() : Arrays.asList((String[]) array.getArray());
  }
}

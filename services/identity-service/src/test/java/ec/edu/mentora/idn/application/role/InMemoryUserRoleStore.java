package ec.edu.mentora.idn.application.role;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.role.UserRoleStorePort;
import ec.edu.mentora.idn.domain.role.DirectPermission;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Roles and direct permissions kept in memory for one institution. */
final class InMemoryUserRoleStore implements UserRoleStorePort {
  private final UUID institution;
  private final Map<UUID, Set<String>> users = new HashMap<>();
  private final Map<UUID, List<DirectPermission>> direct = new HashMap<>();
  private boolean down;
  private Runnable meanwhile = () -> {};

  InMemoryUserRoleStore(UUID institution) {
    this.institution = institution;
  }

  void register(UUID userId, String... roles) {
    users.put(userId, new HashSet<>(Set.of(roles)));
  }

  void goDown() {
    down = true;
  }

  /** Runs once before the next direct permission is written, as another request would. */
  void changeBeforeNextPut(Runnable change) {
    meanwhile = change;
  }

  @Override
  public Optional<Set<String>> find(UUID institutionId, UUID userId) {
    check();
    return institution.equals(institutionId)
        ? Optional.ofNullable(users.get(userId)).map(Set::copyOf)
        : Optional.empty();
  }

  @Override
  public void give(UUID institutionId, UUID userId, String role) {
    check();
    Objects.requireNonNull(users.get(userId)).add(role);
  }

  @Override
  public void take(UUID institutionId, UUID userId, String role) {
    check();
    Objects.requireNonNull(users.get(userId)).remove(role);
  }

  @Override
  public Optional<List<DirectPermission>> findDirect(UUID institutionId, UUID userId) {
    check();
    return institution.equals(institutionId) && users.containsKey(userId)
        ? Optional.of(List.copyOf(direct.getOrDefault(userId, List.of())))
        : Optional.empty();
  }

  @Override
  public boolean keepDirect(
      UUID institutionId,
      UUID userId,
      DirectPermission permission,
      @Nullable DirectPermission replaced) {
    check();
    Runnable change = meanwhile;
    meanwhile = () -> {};
    change.run();
    List<DirectPermission> own = direct.computeIfAbsent(userId, key -> new ArrayList<>());
    DirectPermission stored =
        own.stream()
            .filter(one -> one.effect() == permission.effect())
            .filter(one -> one.permission().equals(permission.permission()))
            .findFirst()
            .orElse(null);
    if (!Objects.equals(stored, replaced)) {
      return false;
    }
    dropDirect(institutionId, userId, permission.effect(), permission.permission());
    own.add(permission);
    return true;
  }

  @Override
  public void dropDirect(
      UUID institutionId, UUID userId, DirectPermission.Effect effect, String permission) {
    check();
    direct
        .getOrDefault(userId, new ArrayList<>())
        .removeIf(one -> one.effect() == effect && one.permission().equals(permission));
  }

  private void check() {
    if (down) {
      throw new ServiceUnavailableException("down");
    }
  }
}

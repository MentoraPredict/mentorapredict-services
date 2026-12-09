package ec.edu.mentora.idn.application.role;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.role.UserRoleStorePort;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Roles kept in memory for one institution. */
final class InMemoryUserRoleStore implements UserRoleStorePort {
  private final UUID institution;
  private final Map<UUID, Set<String>> users = new HashMap<>();
  private boolean down;

  InMemoryUserRoleStore(UUID institution) {
    this.institution = institution;
  }

  void register(UUID userId, String... roles) {
    users.put(userId, new HashSet<>(Set.of(roles)));
  }

  void goDown() {
    down = true;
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

  private void check() {
    if (down) {
      throw new ServiceUnavailableException("down");
    }
  }
}

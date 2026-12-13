package ec.edu.mentora.idn.application.emergency;

import ec.edu.mentora.idn.application.port.out.emergency.EmergencyAccountStorePort;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.EmergencyUse;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.EmergencyUsername;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** Emergency accounts of one institution kept in memory. */
final class InMemoryEmergencyAccounts implements EmergencyAccountStorePort {
  private final Map<EmergencyUsername, EmergencyAccount> accounts = new HashMap<>();
  private final List<EmergencyUse> uses = new ArrayList<>();

  List<EmergencyUse> uses() {
    return List.copyOf(uses);
  }

  @Override
  public Optional<EmergencyAccount> find(UUID institutionId, EmergencyUsername username) {
    return Optional.ofNullable(accounts.get(username));
  }

  @Override
  public boolean hasActive(UUID institutionId) {
    return accounts.values().stream().anyMatch(EmergencyAccount::active);
  }

  @Override
  public boolean isActive(UUID institutionId, UUID accountId) {
    return accounts.values().stream()
        .anyMatch(account -> account.id().equals(accountId) && account.active());
  }

  @Override
  public void save(UUID institutionId, EmergencyAccount account) {
    accounts.put(account.username(), account);
  }

  @Override
  public void record(UUID institutionId, EmergencyUse use) {
    uses.add(use);
  }

  @Override
  public <T> T inTransaction(UUID institutionId, String username, Supplier<T> operation) {
    return operation.get();
  }
}

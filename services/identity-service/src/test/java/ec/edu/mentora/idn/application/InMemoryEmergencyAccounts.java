package ec.edu.mentora.idn.application;

import ec.edu.mentora.idn.application.port.out.EmergencyAccountStore;
import ec.edu.mentora.idn.domain.EmergencyAccount;
import ec.edu.mentora.idn.domain.EmergencyUse;
import ec.edu.mentora.idn.domain.EmergencyUsername;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** Emergency accounts of one institution kept in memory. */
final class InMemoryEmergencyAccounts implements EmergencyAccountStore {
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

package ec.edu.mentora.platform.permission;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Asks identity-service and remembers the answer of each user of each institution for a short time.
 * Only answers that could be read are remembered: once one expires, the user is denied until
 * identity-service answers again.
 */
final class CachedPermissionEvaluator implements PermissionEvaluator {

  static final Duration TIME_TO_LIVE = Duration.ofSeconds(60);

  private final IdentityPermissionsClient identity;
  private final Supplier<Optional<Caller>> currentCaller;
  private final Clock clock;
  private final int maximumUsers;

  /** In order of use, so the first entry is the one to drop. Guarded by itself. */
  private final Map<Key, Entry> cache = new LinkedHashMap<>(16, 0.75f, true);

  /** Counts the evictions, so an answer asked before one is not remembered. Guarded by cache. */
  private long evictions;

  CachedPermissionEvaluator(
      IdentityPermissionsClient identity,
      Supplier<Optional<Caller>> currentCaller,
      Clock clock,
      int maximumUsers) {
    this.identity = identity;
    this.currentCaller = currentCaller;
    this.clock = clock;
    this.maximumUsers = maximumUsers;
  }

  @Override
  public boolean allows(String permission) {
    return grants().containsKey(permission);
  }

  @Override
  public Set<String> scopesOf(String permission) {
    return grants().getOrDefault(permission, Set.of());
  }

  @Override
  public void evict(UUID tenantId, UUID userId) {
    synchronized (cache) {
      evictions++;
      cache.remove(new Key(tenantId.toString(), userId.toString()));
    }
  }

  @Override
  public void evictAll() {
    synchronized (cache) {
      evictions++;
      cache.clear();
    }
  }

  private Map<String, Set<String>> grants() {
    Optional<Caller> caller = currentCaller.get();
    return caller.isPresent() ? grantsOf(caller.get()) : Map.of();
  }

  private Map<String, Set<String>> grantsOf(Caller caller) {
    Key key = new Key(caller.tenantId(), caller.userId());
    Instant askedAt = clock.instant();
    long evictionsBefore;
    synchronized (cache) {
      Entry remembered = cache.get(key);
      if (remembered != null && askedAt.isBefore(remembered.expiresAt())) {
        return remembered.grants();
      }
      evictionsBefore = evictions;
    }
    // Outside the lock: a slow answer for one user must not stop the others.
    Optional<Map<String, Set<String>>> answer = identity.grantsOf(caller.token());
    if (answer.isEmpty()) {
      return Map.of();
    }
    remember(key, new Entry(answer.get(), askedAt.plus(TIME_TO_LIVE)), evictionsBefore);
    return answer.get();
  }

  private void remember(Key key, Entry entry, long evictionsBefore) {
    synchronized (cache) {
      if (evictions != evictionsBefore) {
        return;
      }
      cache.put(key, entry);
      if (cache.size() > maximumUsers) {
        Iterator<Key> leastUsed = cache.keySet().iterator();
        leastUsed.next();
        leastUsed.remove();
      }
    }
  }

  /** The authenticated user of the current request and the token they sent. */
  record Caller(String tenantId, String userId, String token) {
    /** Never shows the token. */
    @Override
    public String toString() {
      return "Caller[tenantId=" + tenantId + ", userId=" + userId + "]";
    }
  }

  private record Key(String tenantId, String userId) {}

  private record Entry(Map<String, Set<String>> grants, Instant expiresAt) {}
}

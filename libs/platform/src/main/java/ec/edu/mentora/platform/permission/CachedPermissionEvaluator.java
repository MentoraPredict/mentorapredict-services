package ec.edu.mentora.platform.permission;

import ec.edu.mentora.platform.permission.IdentityPermissionsClient.Permissions;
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
import org.jspecify.annotations.Nullable;

/**
 * Asks identity-service and remembers the answer of each user of each institution for a short time.
 * Once an answer expires, the user is denied until identity-service answers again. A failure is
 * remembered a few seconds, only for the token that met it.
 */
final class CachedPermissionEvaluator implements PermissionEvaluator {

  static final Duration TIME_TO_LIVE = Duration.ofSeconds(60);

  /** So that a list that checks row by row does not wait for identity-service once per row. */
  static final Duration FAILURE_TIME_TO_LIVE = Duration.ofSeconds(5);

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
    return known().map(held -> held.grants().containsKey(permission)).orElse(false);
  }

  @Override
  public Set<String> scopesOf(String permission) {
    return known().map(held -> held.grants().getOrDefault(permission, Set.of())).orElse(Set.of());
  }

  @Override
  public boolean denies(String permission) {
    return known().map(held -> held.denied().contains(permission)).orElse(true);
  }

  @Override
  public void evict(UUID tenantId, UUID userId) {
    synchronized (cache) {
      evictions++;
      cache
          .keySet()
          .removeIf(
              key ->
                  key.tenantId().equals(tenantId.toString())
                      && key.userId().equals(userId.toString()));
    }
  }

  @Override
  public void evictAll() {
    synchronized (cache) {
      evictions++;
      cache.clear();
    }
  }

  /** Empty without a user, and while identity-service does not say what they may do. */
  private Optional<Permissions> known() {
    return currentCaller.get().flatMap(this::permissionsOf);
  }

  private Optional<Permissions> permissionsOf(Caller caller) {
    Key key = new Key(caller.issuer(), caller.tenantId(), caller.userId());
    int token = caller.token().hashCode();
    Instant askedAt = clock.instant();
    long evictionsBefore;
    synchronized (cache) {
      Entry remembered = cache.get(key);
      if (remembered != null
          && askedAt.isBefore(remembered.expiresAt())
          && (remembered.failedToken() == null || remembered.failedToken().equals(token))) {
        return Optional.ofNullable(remembered.permissions());
      }
      evictionsBefore = evictions;
    }
    // Outside the lock: a slow answer for one user must not stop the others.
    Optional<Permissions> answer = identity.permissionsOf(caller.token());
    Entry entry =
        answer.isPresent()
            ? new Entry(answer.get(), askedAt.plus(TIME_TO_LIVE), null)
            : new Entry(null, clock.instant().plus(FAILURE_TIME_TO_LIVE), token);
    remember(key, entry, evictionsBefore);
    return answer;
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
  record Caller(String issuer, String tenantId, String userId, String token) {
    /** Never shows the token. */
    @Override
    public String toString() {
      return "Caller[issuer=" + issuer + ", tenantId=" + tenantId + ", userId=" + userId + "]";
    }
  }

  /** Two issuers may give the same subject to different people. */
  private record Key(String issuer, String tenantId, String userId) {}

  /** Without permissions when identity-service did not answer to that token. */
  private record Entry(
      @Nullable Permissions permissions, Instant expiresAt, @Nullable Integer failedToken) {}
}

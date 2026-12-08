package ec.edu.mentora.authz.infrastructure.state;

import ec.edu.mentora.authz.application.port.out.AuthorizerStatePort;
import ec.edu.mentora.authz.domain.decision.Reason;
import ec.edu.mentora.authz.domain.decision.RefusalException;
import ec.edu.mentora.authz.domain.decision.StoredState;
import ec.edu.mentora.authz.domain.token.AccessToken;
import io.lettuce.core.RedisException;
import java.util.function.Supplier;

/**
 * Reads the five keys of a token with one command. A connection that went stale while the function
 * was idle gets one more try with a new one.
 */
public final class ValkeyStoredState implements AuthorizerStatePort, AutoCloseable {
  private final ValkeyConnection valkey;

  public ValkeyStoredState(Supplier<String> url) {
    this.valkey = new ValkeyConnection(url);
  }

  @Override
  public StoredState read(AccessToken token) {
    String[] keys = StateKeys.of(token);
    try {
      return fetch(keys);
    } catch (RedisException stale) {
      valkey.reset();
    } catch (IllegalArgumentException invalidAddress) {
      // The cause is dropped: it may repeat the address, which carries a password.
      throw new RefusalException(Reason.STATE_UNAVAILABLE);
    }
    try {
      return fetch(keys);
    } catch (RedisException unavailable) {
      valkey.reset();
      throw new RefusalException(Reason.STATE_UNAVAILABLE, unavailable);
    }
  }

  private StoredState fetch(String[] keys) {
    var values =
        valkey.get().sync().mget(keys).stream().map(entry -> entry.getValueOrElse(null)).toList();
    return new StoredState(
        values.get(0), values.get(1), values.get(2), values.get(3), values.get(4));
  }

  @Override
  public void close() {
    valkey.close();
  }
}

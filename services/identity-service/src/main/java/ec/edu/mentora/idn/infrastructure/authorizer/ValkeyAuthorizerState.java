package ec.edu.mentora.idn.infrastructure.authorizer;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.authorizer.AuthorizerStatePort;
import ec.edu.mentora.idn.domain.session.EndedSession;
import ec.edu.mentora.idn.domain.session.UserRevocation;
import io.lettuce.core.RedisException;
import io.lettuce.core.ScriptOutputType;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Writes the keys of the authorizer contract with one script, which Valkey runs as a whole: the
 * mark never appears without the state it vouches for.
 */
final class ValkeyAuthorizerState implements AuthorizerStatePort {
  private static final String PREFIX = "mp:authz:v1:";

  // KEYS: installation, mark, one per user, then one per session. ARGV: identifier, number of
  // users, moment and expiry per user, then expiry per session.
  private static final String PUBLISH =
      """
      redis.call('SET', KEYS[1], ARGV[1])
      local users = tonumber(ARGV[2])
      for key = 3, 2 + users do
        local moment = ARGV[2 * key - 3]
        local current = tonumber(redis.call('GET', KEYS[key]) or '')
        if current == nil or current < tonumber(moment) then
          redis.call('SET', KEYS[key], moment, 'EXAT', ARGV[2 * key - 2])
        end
      end
      for key = 3 + users, #KEYS do
        redis.call('SET', KEYS[key], '1', 'EXAT', ARGV[key + users])
      end
      redis.call('SET', KEYS[2], '1')
      return 1
      """;

  private final ValkeyConnection valkey;

  ValkeyAuthorizerState(ValkeyConnection valkey) {
    this.valkey = valkey;
  }

  @Override
  public void publish(
      UUID institutionId,
      List<UserRevocation> revocations,
      List<EndedSession> sessions,
      Duration kept) {
    List<String> keys = new ArrayList<>();
    List<String> values = new ArrayList<>();
    keys.add(PREFIX + "installation");
    keys.add(PREFIX + "revocations:ready");
    values.add(institutionId.toString());
    values.add(Integer.toString(revocations.size()));
    for (UserRevocation user : revocations) {
      var moment = user.revocation().revokedBefore();
      keys.add(PREFIX + "revoked:user:" + institutionId + ":" + user.userId());
      values.add(Long.toString(moment.getEpochSecond()));
      values.add(Long.toString(moment.plus(kept).getEpochSecond()));
    }
    for (EndedSession session : sessions) {
      keys.add(PREFIX + "revoked:session:" + institutionId + ":" + session.sessionId());
      values.add(Long.toString(session.endedAt().plus(kept).getEpochSecond()));
    }
    try {
      valkey
          .get()
          .sync()
          .eval(
              PUBLISH,
              ScriptOutputType.INTEGER,
              keys.toArray(String[]::new),
              values.toArray(String[]::new));
    } catch (RedisException unavailable) {
      throw new ServiceUnavailableException(
          "The authorizer state could not be written", unavailable);
    }
  }
}

package ec.edu.mentora.idn.infrastructure.authorizationstate;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.authorizationstate.InstitutionStatePort;
import ec.edu.mentora.idn.infrastructure.authorizationstate.AuthorizationStateConfiguration.ValkeyConnection;
import io.lettuce.core.RedisException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Reads {@code institution:<tid>} from the Valkey of the authorization state contract, which
 * tenant-service writes. Without that Valkey nothing says an institution is suspended, so nobody is
 * refused.
 */
@Configuration(proxyBeanMethods = false)
class InstitutionStateConfiguration {

  private static final Logger LOG = LoggerFactory.getLogger(InstitutionStateConfiguration.class);
  private static final String PREFIX = "mp:authz:v1:institution:";

  @Bean
  InstitutionStatePort institutionState(ObjectProvider<ValkeyConnection> connections) {
    ValkeyConnection valkey = connections.getIfAvailable();
    if (valkey == null) {
      LOG.warn("Suspensions are not applied: the authorization state is not enabled");
      return institutionId -> false;
    }
    return institutionId -> suspended(valkey, institutionId);
  }

  /** Only the exact word suspends: tenant-service writes it again every few seconds. */
  private static boolean suspended(ValkeyConnection valkey, UUID institutionId) {
    try {
      // Resilience (circuit breaker): the read at sign-in.
      return "SUSPENDED".equals(valkey.call(commands -> commands.get(PREFIX + institutionId)));
    } catch (RedisException unavailable) {
      throw new ServiceUnavailableException(
          "The state of the institution could not be read", unavailable);
    }
  }
}

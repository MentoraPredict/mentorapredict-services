package ec.edu.mentora.authz.infrastructure.config;

import com.nimbusds.jose.util.JSONObjectUtils;
import ec.edu.mentora.authz.application.port.out.UsageKeyPort;
import ec.edu.mentora.authz.domain.decision.Reason;
import ec.edu.mentora.authz.domain.decision.RefusalException;
import java.text.ParseException;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * The secret of the function: a JSON object with {@code valkeyUrl} and {@code usageKey}. It is read
 * when first needed and kept; while a value is missing it is read again.
 */
final class AuthorizerSecret implements UsageKeyPort {
  private final Supplier<String> document;
  private Map<String, Object> values = Map.of();

  AuthorizerSecret(Supplier<String> document) {
    this.document = document;
  }

  @Override
  public Optional<String> usageKey() {
    return value("usageKey");
  }

  String valkeyUrl() {
    return value("valkeyUrl").orElseThrow(() -> new RefusalException(Reason.NOT_CONFIGURED));
  }

  private synchronized Optional<String> value(String name) {
    if (!values.containsKey(name)) {
      values = load();
    }
    return values.get(name) instanceof String text && !text.isBlank()
        ? Optional.of(text)
        : Optional.empty();
  }

  private Map<String, Object> load() {
    try {
      return JSONObjectUtils.parse(document.get());
    } catch (ParseException unreadable) {
      // The cause is dropped: it may repeat the secret.
      throw new RefusalException(Reason.NOT_CONFIGURED);
    } catch (RuntimeException unavailable) {
      throw new RefusalException(Reason.NOT_CONFIGURED, unavailable);
    }
  }
}

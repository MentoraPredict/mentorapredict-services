package ec.edu.mentora.authz.infrastructure.config;

import com.nimbusds.jose.util.JSONObjectUtils;
import ec.edu.mentora.authz.domain.token.TrustedIssuer;
import java.net.URI;
import java.text.ParseException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Reads the trusted issuers from a JSON object keyed by the {@code iss} value, each with {@code
 * jwksUri}, {@code audience} and {@code maxLifetimeSeconds}.
 */
final class IssuerSettings {
  private static final String VARIABLE = "AUTHZ_TRUSTED_ISSUERS";

  private IssuerSettings() {}

  static List<TrustedIssuer> parse(@Nullable String document) {
    if (document == null || document.isBlank()) {
      throw invalid();
    }
    try {
      var all = JSONObjectUtils.parse(document);
      List<TrustedIssuer> issuers = new ArrayList<>();
      for (String name : all.keySet()) {
        issuers.add(issuer(name, JSONObjectUtils.getJSONObject(all, name)));
      }
      if (issuers.isEmpty()) {
        throw invalid();
      }
      return List.copyOf(issuers);
    } catch (ParseException unreadable) {
      throw new IllegalStateException(VARIABLE + " cannot be read", unreadable);
    }
  }

  private static TrustedIssuer issuer(String name, @Nullable Map<String, Object> entry)
      throws ParseException {
    if (entry == null
        || !(entry.get("jwksUri") instanceof String keySet)
        || !(entry.get("audience") instanceof String audience)
        || !entry.containsKey("maxLifetimeSeconds")) {
      throw invalid();
    }
    var lifetime = Duration.ofSeconds(JSONObjectUtils.getLong(entry, "maxLifetimeSeconds"));
    return new TrustedIssuer(name, URI.create(keySet), audience, lifetime);
  }

  private static IllegalStateException invalid() {
    return new IllegalStateException(
        VARIABLE + " needs issuers with jwksUri, audience and maxLifetimeSeconds");
  }
}

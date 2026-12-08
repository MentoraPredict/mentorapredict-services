package ec.edu.mentora.idn.infrastructure.keycloak;

import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** The account fields used to confirm ownership and recover provisioning attempts. */
record KeycloakUser(
    @Nullable String id,
    @Nullable String username,
    @Nullable String email,
    @Nullable Map<String, List<String>> attributes) {

  /** Values of a user attribute, or an empty list. */
  List<String> attribute(String name) {
    Map<String, List<String>> all = attributes;
    List<String> values = all == null ? null : all.get(name);
    return values == null ? List.of() : List.copyOf(values);
  }
}

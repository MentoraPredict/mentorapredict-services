package ec.edu.mentora.idn.infrastructure.keycloak;

import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** The part of a Keycloak user that the service needs. It deliberately holds no personal data. */
record KeycloakUser(@Nullable String id, @Nullable Map<String, List<String>> attributes) {

  /** Values of a user attribute, or an empty list. */
  List<String> attribute(String name) {
    Map<String, List<String>> all = attributes;
    List<String> values = all == null ? null : all.get(name);
    return values == null ? List.of() : List.copyOf(values);
  }
}

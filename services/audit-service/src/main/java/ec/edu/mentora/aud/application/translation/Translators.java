package ec.edu.mentora.aud.application.translation;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The translators the service knows, by the type of event each one reads. */
public final class Translators {
  private final Map<String, AuditTranslator> byType = new HashMap<>();

  public Translators(List<AuditTranslator> translators) {
    for (AuditTranslator translator : translators) {
      if (byType.put(translator.eventType(), translator) != null) {
        throw new IllegalArgumentException("Two translators for " + translator.eventType());
      }
    }
  }

  /** The translators that exist today: events that identity-service and tenant-service publish. */
  public static Translators standard() {
    return new Translators(
        List.of(
            new UserCreatedTranslator(),
            new SessionsRevokedTranslator(),
            ModuleToggledTranslator.activated(),
            ModuleToggledTranslator.deactivated(),
            new PermissionsChangedTranslator(),
            new ParameterChangedTranslator()));
  }

  public Optional<AuditTranslator> forType(String eventType) {
    return Optional.ofNullable(byType.get(eventType));
  }
}

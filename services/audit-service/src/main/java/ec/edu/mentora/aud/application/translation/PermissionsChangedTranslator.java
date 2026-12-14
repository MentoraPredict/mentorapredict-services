package ec.edu.mentora.aud.application.translation;

import ec.edu.mentora.aud.domain.record.AuditEntry;
import ec.edu.mentora.aud.domain.record.FieldChange;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * {@code EVT-IDN-PermisosModificados}: a role of an account, or a permission given or denied to it,
 * changed. Roles and permission codes are not personal data, so their values are kept as they are.
 */
public final class PermissionsChangedTranslator implements AuditTranslator {

  @Override
  public String eventType() {
    return "EVT-IDN-PermisosModificados";
  }

  @Override
  public AuditEntry translate(BusinessEvent event) {
    Map<String, Object> data = event.data();
    String person = DerivedEntry.uuid(data, "personId").toString();
    String before = DerivedEntry.optionalText(data, "before");
    String after = DerivedEntry.optionalText(data, "after");
    if (before == null && after == null) {
      throw new IllegalArgumentException("The event data needs before or after");
    }
    if (data.containsKey("role")) {
      return change(
          event,
          "ROLE_CHANGE",
          new Changed("role", before, after),
          Map.of("personId", person, "role", DerivedEntry.text(data, "role")));
    }
    String permission = DerivedEntry.text(data, "permission");
    String effect = DerivedEntry.text(data, "effect");
    return change(
        event,
        "PERMISSION_CHANGE",
        new Changed(
            "permission." + effect.toLowerCase(Locale.ROOT) + ":" + permission, before, after),
        Map.of("personId", person, "permission", permission, "effect", effect));
  }

  private record Changed(String field, @Nullable String before, @Nullable String after) {}

  private static AuditEntry change(
      BusinessEvent event, String purpose, Changed changed, Map<String, Object> details) {
    return DerivedEntry.change(
        event,
        new DerivedEntry.Change(
            "USER_PERMISSIONS",
            DerivedEntry.uuid(event.data(), "accountId"),
            purpose,
            List.of(
                new FieldChange(changed.field(), null, null, changed.before(), changed.after())),
            details));
  }
}

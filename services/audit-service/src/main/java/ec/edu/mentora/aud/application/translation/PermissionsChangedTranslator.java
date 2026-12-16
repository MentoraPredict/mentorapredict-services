package ec.edu.mentora.aud.application.translation;

import ec.edu.mentora.aud.domain.record.AuditEntry;
import ec.edu.mentora.aud.domain.record.FieldChange;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * {@code EVT-IDN-PermisosModificados}: a role of an account, or a permission given or denied to it,
 * changed, or what a custom role allows. Roles and permission codes are not personal data, so their
 * values are kept as they are.
 */
public final class PermissionsChangedTranslator implements AuditTranslator {

  @Override
  public String eventType() {
    return "EVT-IDN-PermisosModificados";
  }

  @Override
  public AuditEntry translate(BusinessEvent event) {
    Map<String, Object> data = event.data();
    if (!data.containsKey("accountId")) {
      return roleDefinition(event);
    }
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

  /**
   * A custom role was edited or deleted: the event names no account, and lists the permissions it
   * had and has. Each permission added or taken away is one field, whatever the size of the role.
   */
  private static AuditEntry roleDefinition(BusinessEvent event) {
    String role = DerivedEntry.text(event.data(), "role");
    String prefix = "CUSTOM:";
    if (!role.startsWith(prefix)) {
      throw new IllegalArgumentException("Only a custom role can be redefined");
    }
    Set<String> before = codes(DerivedEntry.optionalText(event.data(), "before"));
    Set<String> after = codes(DerivedEntry.optionalText(event.data(), "after"));
    List<FieldChange> changes = new ArrayList<>();
    for (String code : before) {
      if (!after.contains(code)) {
        changes.add(new FieldChange("permission:" + code, null, null, "GRANTED", null));
      }
    }
    for (String code : after) {
      if (!before.contains(code)) {
        changes.add(new FieldChange("permission:" + code, null, null, null, "GRANTED"));
      }
    }
    return DerivedEntry.change(
        event,
        new DerivedEntry.Change(
            "ROLE_DEFINITION",
            UUID.fromString(role.substring(prefix.length())),
            "ROLE_DEFINITION_CHANGE",
            changes,
            Map.of("role", role)));
  }

  private static Set<String> codes(@Nullable String joined) {
    Set<String> codes = new TreeSet<>();
    if (joined != null) {
      for (String code : joined.split(",", -1)) {
        if (!code.isBlank()) {
          codes.add(code.strip());
        }
      }
    }
    return codes;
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

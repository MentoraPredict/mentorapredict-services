package ec.edu.mentora.aud.application.translation;

import ec.edu.mentora.aud.domain.record.AuditEntry;
import ec.edu.mentora.aud.domain.record.FieldChange;
import java.util.List;
import java.util.Map;

/**
 * {@code EVT-TEN-ModuloActivado} and {@code EVT-TEN-ModuloDesactivado}: the institution turned a
 * module on or off. The resource is the institution; the module is in the change.
 */
public final class ModuleToggledTranslator implements AuditTranslator {
  private final String eventType;
  private final String purpose;
  private final String oldState;
  private final String newState;

  private ModuleToggledTranslator(String eventType, String purpose, boolean activation) {
    this.eventType = eventType;
    this.purpose = purpose;
    this.oldState = activation ? "INACTIVE" : "ACTIVE";
    this.newState = activation ? "ACTIVE" : "INACTIVE";
  }

  public static ModuleToggledTranslator activated() {
    return new ModuleToggledTranslator("EVT-TEN-ModuloActivado", "MODULE_ACTIVATION", true);
  }

  public static ModuleToggledTranslator deactivated() {
    return new ModuleToggledTranslator("EVT-TEN-ModuloDesactivado", "MODULE_DEACTIVATION", false);
  }

  @Override
  public String eventType() {
    return eventType;
  }

  @Override
  public AuditEntry translate(BusinessEvent event) {
    String module = DerivedEntry.text(event.data(), "modulo");
    return DerivedEntry.change(
        event,
        new DerivedEntry.Change(
            "INSTITUTION_MODULE",
            event.tenantId(),
            purpose,
            List.of(new FieldChange("module." + module, null, null, oldState, newState)),
            Map.of("module", module)));
  }
}

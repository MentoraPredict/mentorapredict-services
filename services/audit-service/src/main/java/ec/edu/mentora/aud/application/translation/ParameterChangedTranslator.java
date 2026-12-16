package ec.edu.mentora.aud.application.translation;

import ec.edu.mentora.aud.domain.record.AuditEntry;
import ec.edu.mentora.aud.domain.record.FieldChange;
import java.util.List;
import java.util.Map;

/**
 * {@code EVT-TEN-ParametroModificado}: a version of a parameter of the institution was added or
 * archived. The resource is the institution; the parameter is in the change.
 */
public final class ParameterChangedTranslator implements AuditTranslator {

  @Override
  public String eventType() {
    return "EVT-TEN-ParametroModificado";
  }

  @Override
  public AuditEntry translate(BusinessEvent event) {
    Map<String, Object> data = event.data();
    String parameter = DerivedEntry.text(data, "parametro");
    String purpose =
        switch (DerivedEntry.text(data, "accion")) {
          case "VERSION_AGREGADA" -> "PARAMETER_CHANGE";
          case "VERSION_ARCHIVADA" -> "PARAMETER_ARCHIVAL";
          default -> throw new IllegalArgumentException("The event data has an unknown accion");
        };
    return DerivedEntry.change(
        event,
        new DerivedEntry.Change(
            "INSTITUTION_PARAMETER",
            event.tenantId(),
            purpose,
            List.of(
                new FieldChange(
                    "parameter." + parameter,
                    null,
                    null,
                    DerivedEntry.optionalText(data, "valorAnterior"),
                    DerivedEntry.optionalText(data, "valorNuevo"))),
            Map.of("parameter", parameter, "validFrom", DerivedEntry.text(data, "vigenteDesde"))));
  }
}

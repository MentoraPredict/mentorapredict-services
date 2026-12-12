package ec.edu.mentora.aud.application.translation;

import ec.edu.mentora.aud.domain.record.AuditEntry;
import ec.edu.mentora.aud.domain.record.FieldChange;
import java.util.List;
import java.util.Map;

/** {@code EVT-IDN-UsuarioCreado}: an account was created and linked to a person. */
public final class UserCreatedTranslator implements AuditTranslator {

  @Override
  public String eventType() {
    return "EVT-IDN-UsuarioCreado";
  }

  @Override
  public AuditEntry translate(BusinessEvent event) {
    return DerivedEntry.change(
        event,
        new DerivedEntry.Change(
            "USER_ACCOUNT",
            DerivedEntry.uuid(event.data(), "accountId"),
            "ACCOUNT_CREATION",
            List.of(new FieldChange("account", null, null, null, "CREATED")),
            Map.of("personId", DerivedEntry.uuid(event.data(), "personId").toString())));
  }
}

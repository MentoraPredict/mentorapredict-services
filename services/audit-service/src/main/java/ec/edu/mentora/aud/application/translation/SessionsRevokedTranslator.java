package ec.edu.mentora.aud.application.translation;

import ec.edu.mentora.aud.domain.record.AuditEntry;
import ec.edu.mentora.aud.domain.record.FieldChange;
import java.util.List;
import java.util.Map;

/** {@code EVT-IDN-SesionesRevocadas}: the sessions of an account were closed. */
public final class SessionsRevokedTranslator implements AuditTranslator {

  @Override
  public String eventType() {
    return "EVT-IDN-SesionesRevocadas";
  }

  @Override
  public AuditEntry translate(BusinessEvent event) {
    return DerivedEntry.change(
        event,
        new DerivedEntry.Change(
            "USER_SESSIONS",
            DerivedEntry.uuid(event.data(), "accountId"),
            "SESSION_REVOCATION",
            List.of(new FieldChange("sessions", null, null, null, "REVOKED")),
            Map.of(
                "personId",
                DerivedEntry.uuid(event.data(), "personId").toString(),
                "revokedBefore",
                DerivedEntry.text(event.data(), "revokedBefore"))));
  }
}

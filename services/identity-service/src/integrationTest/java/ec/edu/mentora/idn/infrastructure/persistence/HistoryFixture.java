package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.domain.history.HistoryRecord;
import ec.edu.mentora.idn.domain.history.HistoryRecord.FieldChange;
import java.util.List;
import java.util.UUID;

/** Test support: a change written the way a store writes it. */
final class HistoryFixture {
  static final FieldChange REALM = new FieldChange("realm", "a", "b");

  private HistoryFixture() {}

  static void saved(InstitutionJdbc db, UUID institution, UUID author) {
    db.run(
        institution,
        () -> {
          new HistoryStatements(db)
              .append(
                  institution, HistoryRecord.keycloakSaved(institution, author, List.of(REALM)));
          return Boolean.TRUE;
        });
  }
}

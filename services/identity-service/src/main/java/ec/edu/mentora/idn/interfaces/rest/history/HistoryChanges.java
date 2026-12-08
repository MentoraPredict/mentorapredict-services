package ec.edu.mentora.idn.interfaces.rest.history;

import ec.edu.mentora.idn.domain.history.FieldChange;
import ec.edu.mentora.idn.interfaces.rest.model.HistoryChange;

final class HistoryChanges {
  private HistoryChanges() {}

  static HistoryChange of(FieldChange change) {
    HistoryChange answer = new HistoryChange(change.field());
    if (change.before() != null) {
      answer.setBefore(change.before());
    }
    if (change.after() != null) {
      answer.setAfter(change.after());
    }
    return answer;
  }
}

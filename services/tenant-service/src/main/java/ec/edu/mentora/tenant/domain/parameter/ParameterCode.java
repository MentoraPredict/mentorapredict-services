package ec.edu.mentora.tenant.domain.parameter;

import java.util.Optional;

/** The parameters of an institution that keep a history of versions. */
public enum ParameterCode {
  /** How many grading periods the school year has and of which type (HU-TEN-005). */
  GRADING_PERIODS;

  /** The parameter with this code, or empty when the text is not the code of one. */
  public static Optional<ParameterCode> find(String text) {
    for (ParameterCode code : values()) {
      if (code.name().equals(text)) {
        return Optional.of(code);
      }
    }
    return Optional.empty();
  }
}

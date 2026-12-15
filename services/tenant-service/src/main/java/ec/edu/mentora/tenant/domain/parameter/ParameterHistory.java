package ec.edu.mentora.tenant.domain.parameter;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Every version of one parameter, from the oldest. It answers which value applied on a day without
 * ever looking at today, so the answer for a day in the past does not change when the parameter
 * changes later.
 */
public final class ParameterHistory {
  /**
   * A version with the last day it applies.
   *
   * @param version the version
   * @param validUntil the day before the next version starts; null while it is the last one
   */
  public record Dated(ParameterVersion version, @Nullable LocalDate validUntil) {}

  private final ParameterCode code;
  private final List<ParameterVersion> versions;

  /**
   * Creates the history of a parameter.
   *
   * @param code the parameter
   * @param versions its versions in any order; none may share the day it starts
   */
  public ParameterHistory(ParameterCode code, List<ParameterVersion> versions) {
    List<ParameterVersion> sorted = new ArrayList<>(versions);
    sorted.sort(Comparator.comparing(ParameterVersion::validFrom));
    for (int i = 0; i < sorted.size(); i++) {
      if (sorted.get(i).code() != code) {
        throw new IllegalArgumentException("A version belongs to another parameter");
      }
      if (i > 0 && sorted.get(i).validFrom().equals(sorted.get(i - 1).validFrom())) {
        throw new IllegalArgumentException("Two versions start on the same day");
      }
    }
    this.code = code;
    this.versions = List.copyOf(sorted);
  }

  /** The parameter. */
  public ParameterCode code() {
    return code;
  }

  /** Every version with its last day, from the oldest to the newest. */
  public List<Dated> all() {
    List<Dated> dated = new ArrayList<>();
    for (int i = 0; i < versions.size(); i++) {
      LocalDate until =
          i + 1 < versions.size() ? versions.get(i + 1).validFrom().minusDays(1) : null;
      dated.add(new Dated(versions.get(i), until));
    }
    return List.copyOf(dated);
  }

  /** The version that applied on the day; empty before the first version. */
  public Optional<Dated> at(LocalDate day) {
    return all().stream()
        .filter(dated -> !dated.version().validFrom().isAfter(day))
        .reduce((older, newer) -> newer);
  }

  /** The versions that start after the day, the nearest first. */
  public List<Dated> startingAfter(LocalDate day) {
    return all().stream().filter(dated -> dated.version().validFrom().isAfter(day)).toList();
  }

  /** The newest version, or empty when there is none. */
  public Optional<ParameterVersion> latest() {
    return versions.isEmpty() ? Optional.empty() : Optional.of(versions.getLast());
  }
}

package ec.edu.mentora.aud.domain.breach;

import java.util.List;

/**
 * A breach with what the trail shows it reached.
 *
 * @param breach the breach
 * @param affected the resources read or changed within it, fixed when it was registered
 */
public record BreachReport(Breach breach, List<AffectedResource> affected) {
  public BreachReport {
    affected = List.copyOf(affected);
  }
}

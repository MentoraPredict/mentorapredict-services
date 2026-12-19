package ec.edu.mentora.tenant.domain.institution;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** The calendar of the institutions: the day is the one of Ecuador, not the one of the server. */
public final class SchoolCalendar {
  /** The time zone of the institutions: Ecuador mainland, which is UTC-5 all year. */
  public static final ZoneId ZONE = ZoneId.of("America/Guayaquil");

  private SchoolCalendar() {}

  /** The day, in the zone of the institutions, at the instant. */
  public static LocalDate dayOf(Instant instant) {
    return instant.atZone(ZONE).toLocalDate();
  }
}

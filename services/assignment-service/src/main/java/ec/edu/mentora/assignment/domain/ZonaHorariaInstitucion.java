package ec.edu.mentora.assignment.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Objects;

/**
 * Institution time zone used to interpret, display and evaluate due dates.
 *
 * <p>Due dates are always persisted and exchanged as UTC instants. The institution zone only
 * decides how a due date is displayed to people and when a local deadline starts being overdue.
 * Ecuador mainland uses {@code America/Guayaquil} (UTC-5 all year), which is the default.
 */
public final class ZonaHorariaInstitucion {

  public static final String POR_DEFECTO = "America/Guayaquil";

  private final ZoneId zona;

  public ZonaHorariaInstitucion(ZoneId zona) {
    this.zona = Objects.requireNonNull(zona, "zona");
  }

  public static ZonaHorariaInstitucion de(String identificador) {
    if (identificador == null || identificador.isBlank()) {
      throw new IllegalArgumentException("La zona horaria institucional es obligatoria");
    }
    return new ZonaHorariaInstitucion(ZoneId.of(identificador.trim()));
  }

  public ZoneId zona() {
    return zona;
  }

  /** Converts an instant stored in UTC to the offset date-time displayed by the institution. */
  public OffsetDateTime mostrar(Instant instante) {
    Objects.requireNonNull(instante, "instante");
    return OffsetDateTime.ofInstant(instante, zona);
  }

  /** Normalizes a date-time received with an offset to the UTC instant that is persisted. */
  public Instant aUtc(OffsetDateTime fecha) {
    Objects.requireNonNull(fecha, "fecha");
    return fecha.toInstant();
  }

  /** Local calendar date of an instant in the institution zone. */
  public LocalDate fechaInstitucional(Instant instante) {
    Objects.requireNonNull(instante, "instante");
    return instante.atZone(zona).toLocalDate();
  }

  /** Local date-time of an instant in the institution zone. */
  public LocalDateTime fechaHoraInstitucional(Instant instante) {
    Objects.requireNonNull(instante, "instante");
    return instante.atZone(zona).toLocalDateTime();
  }

  /**
   * Evaluates whether the due date has been reached, comparing both instants in the institution
   * zone. The boundary is inclusive: exactly at the due date the assignment is already overdue.
   */
  public boolean estaVencida(Instant venceEn, Instant ahora) {
    Objects.requireNonNull(venceEn, "venceEn");
    Objects.requireNonNull(ahora, "ahora");
    ZonedDateTime limite = venceEn.atZone(zona);
    ZonedDateTime referencia = ahora.atZone(zona);
    return !referencia.toLocalDateTime().isBefore(limite.toLocalDateTime());
  }
}

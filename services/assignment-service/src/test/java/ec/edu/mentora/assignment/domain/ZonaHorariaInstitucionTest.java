package ec.edu.mentora.assignment.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

/** Due dates are stored in UTC and displayed and evaluated in America/Guayaquil. */
@SuppressWarnings("NullAway") // Null arguments are part of the validation cases.
class ZonaHorariaInstitucionTest {

  private static final ZoneId GUAYAQUIL = ZoneId.of("America/Guayaquil");
  private static final ZonaHorariaInstitucion ZONA =
      ZonaHorariaInstitucion.de(ZonaHorariaInstitucion.POR_DEFECTO);

  @Test
  void defaultsToAmericaGuayaquil() {
    assertThat(ZonaHorariaInstitucion.POR_DEFECTO).isEqualTo("America/Guayaquil");
    assertThat(ZONA.zona()).isEqualTo(GUAYAQUIL);
    assertThat(ZonaHorariaInstitucion.de("  America/Guayaquil  ").zona()).isEqualTo(GUAYAQUIL);
  }

  @Test
  void displaysAUtcInstantWithTheInstitutionOffset() {
    Instant limiteUtc = Instant.parse("2026-09-10T02:00:00Z");

    OffsetDateTime mostrado = ZONA.mostrar(limiteUtc);

    assertThat(mostrado).isEqualTo(OffsetDateTime.parse("2026-09-09T21:00:00-05:00"));
    assertThat(mostrado.getOffset()).isEqualTo(ZoneOffset.ofHours(-5));
    assertThat(mostrado.toInstant()).isEqualTo(limiteUtc);
  }

  @Test
  void normalizesAReceivedOffsetToTheUtcInstantThatIsPersisted() {
    OffsetDateTime recibido = OffsetDateTime.parse("2026-09-09T21:00:00-05:00");

    Instant utc = ZONA.aUtc(recibido);

    assertThat(utc).isEqualTo(Instant.parse("2026-09-10T02:00:00Z"));
  }

  @Test
  void derivesTheLocalDateAndTimeInTheInstitutionZone() {
    Instant instante = Instant.parse("2026-09-10T02:30:00Z");

    assertThat(ZONA.fechaInstitucional(instante)).isEqualTo(LocalDate.of(2026, 9, 9));
    assertThat(ZONA.fechaHoraInstitucional(instante))
        .isEqualTo(LocalDateTime.of(2026, 9, 9, 21, 30));
  }

  @Test
  void evaluatesTheDueDateBoundaryInTheInstitutionZone() {
    Instant vence = Instant.parse("2026-09-10T02:00:00Z");

    assertThat(ZONA.estaVencida(vence, Instant.parse("2026-09-10T01:59:59Z"))).isFalse();
    assertThat(ZONA.estaVencida(vence, vence)).isTrue();
    assertThat(ZONA.estaVencida(vence, Instant.parse("2026-09-10T02:00:01Z"))).isTrue();
  }

  @Test
  void aLocalDeadlineAtMidnightIsEvaluatedAgainstTheGuayaquilCalendar() {
    OffsetDateTime medianocheLocal = OffsetDateTime.parse("2026-09-10T00:00:00-05:00");
    Instant vence = ZONA.aUtc(medianocheLocal);

    assertThat(vence).isEqualTo(Instant.parse("2026-09-10T05:00:00Z"));
    assertThat(ZONA.fechaInstitucional(vence)).isEqualTo(LocalDate.of(2026, 9, 10));
    assertThat(ZONA.estaVencida(vence, Instant.parse("2026-09-10T04:59:59Z"))).isFalse();
    assertThat(ZONA.estaVencida(vence, Instant.parse("2026-09-10T05:00:00Z"))).isTrue();
    assertThat(ZONA.estaVencida(vence, Instant.parse("2026-09-10T05:00:01Z"))).isTrue();
  }

  @Test
  void rejectsAnEmptyOrUnknownZone() {
    assertThatThrownBy(() -> ZonaHorariaInstitucion.de(" "))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> ZonaHorariaInstitucion.de(null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> ZonaHorariaInstitucion.de("Not/AZone"))
        .isInstanceOf(RuntimeException.class);
    assertThatThrownBy(() -> new ZonaHorariaInstitucion(null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void rejectsNullInstants() {
    assertThatThrownBy(() -> ZONA.mostrar(null)).isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> ZONA.aUtc(null)).isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> ZONA.fechaInstitucional(null))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> ZONA.fechaHoraInstitucional(null))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> ZONA.estaVencida(null, Instant.now()))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> ZONA.estaVencida(Instant.now(), null))
        .isInstanceOf(NullPointerException.class);
  }
}

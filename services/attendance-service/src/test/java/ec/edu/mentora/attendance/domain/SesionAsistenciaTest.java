package ec.edu.mentora.attendance.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SesionAsistenciaTest {

  @Test
  void closingAnOpenSessionUsesTheProvidedServerInstant() {
    Instant openedAt = Instant.parse("2026-11-30T12:00:00Z");
    Instant closedAt = Instant.parse("2026-11-30T12:45:00Z");
    SesionAsistencia session =
        new SesionAsistencia(
            UUID.randomUUID(),
            UUID.randomUUID(),
            UUID.randomUUID(),
            LocalDate.parse("2026-11-30"),
            SesionAsistencia.EstadoSesion.ABIERTA,
            openedAt,
            null);

    SesionAsistencia closed = session.cerrar(closedAt);

    assertThat(closed.estado()).isEqualTo(SesionAsistencia.EstadoSesion.CERRADA);
    assertThat(closed.cerradaEn()).isEqualTo(closedAt);
  }

  @Test
  void openSessionCannotHaveClosingInstant() {
    assertThatIllegalArgumentException()
        .isThrownBy(
            () ->
                new SesionAsistencia(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    LocalDate.now(),
                    SesionAsistencia.EstadoSesion.ABIERTA,
                    Instant.now(),
                    Instant.now()));
  }
}

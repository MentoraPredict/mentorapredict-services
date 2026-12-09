package ec.edu.mentora.sample.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.sample.domain.Muestra;
import ec.edu.mentora.sample.domain.event.MuestraRegistrada;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** Unit test of the in-memory adapter. */
class MuestraEnMemoriaRepositoryTest {

  private final MuestraEnMemoriaRepository repositorio = new MuestraEnMemoriaRepository();

  @Test
  void rechazaEventoQueNoCorrespondeALaMuestraSinGuardarNada() {
    Instant fecha = Instant.parse("2026-11-25T10:00:00Z");
    Muestra muestra = new Muestra("m-1", "Primera", fecha);
    MuestraRegistrada evento = new MuestraRegistrada("otra", "Primera", fecha);

    assertThatThrownBy(() -> repositorio.guardar(muestra, evento))
        .isInstanceOf(IllegalArgumentException.class);

    assertThat(repositorio.buscarPorId("m-1")).isEmpty();
    assertThat(repositorio.eventosPendientes()).isEmpty();
  }
}

package ec.edu.mentora.aca.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.aca.application.port.in.SolicitudPagina;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SolicitudPaginaTest {
  @Test
  void validaLimitesYAplicaPredeterminado() {
    assertThat(new SolicitudPagina(0, Optional.empty()).tamano()).isEqualTo(50);
    assertThat(new SolicitudPagina(200, Optional.empty()).tamano()).isEqualTo(200);
    assertThatThrownBy(() -> new SolicitudPagina(-1, Optional.empty()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new SolicitudPagina(201, Optional.empty()))
        .isInstanceOf(IllegalArgumentException.class);
  }
}

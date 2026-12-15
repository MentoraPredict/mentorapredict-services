package ec.edu.mentora.aca.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ec.edu.mentora.aca.application.port.in.ActualizarNivelCommand;
import ec.edu.mentora.aca.application.port.out.GradoCursoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.aca.domain.EstadoNivelEducativo;
import ec.edu.mentora.aca.domain.NivelEducativo;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DesactivarNivelServiceTest {
  @Test
  void rechazaCursosActivosYPermiteCuandoNoExisten() {
    var niveles = mock(NivelEducativoRepositoryPort.class);
    var cursos = mock(GradoCursoRepositoryPort.class);
    UUID id = UUID.randomUUID();
    var nivel = NivelEducativo.activo(id, "EGB", "Nivel", 1);
    var comando = new ActualizarNivelCommand(id, "EGB", "Nivel", 1, EstadoNivelEducativo.INACTIVO);
    when(niveles.buscarParaActualizar(id)).thenReturn(Optional.of(nivel));
    when(cursos.existeActivoEnNivel(id)).thenReturn(true, false);
    when(niveles.actualizar(org.mockito.ArgumentMatchers.any())).thenReturn(1);
    TenantContext.set(UUID.randomUUID());
    try {
      var servicio = new ActualizarNivelService(niveles, cursos);
      assertThatThrownBy(() -> servicio.actualizar(comando))
          .isInstanceOf(DependenciasActivasException.class);
      assertThat(servicio.actualizar(comando).estado()).isEqualTo(EstadoNivelEducativo.INACTIVO);
    } finally {
      TenantContext.clear();
    }
  }
}

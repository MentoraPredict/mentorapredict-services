package ec.edu.mentora.aca.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ec.edu.mentora.aca.application.port.in.ActualizarCursoCommand;
import ec.edu.mentora.aca.application.port.out.GradoCursoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.ParaleloGrupoRepositoryPort;
import ec.edu.mentora.aca.domain.CodigoInstitucional;
import ec.edu.mentora.aca.domain.EstadoCurso;
import ec.edu.mentora.aca.domain.GradoCurso;
import ec.edu.mentora.aca.domain.NivelEducativo;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DesactivarCursoServiceTest {
  @Test
  void rechazaParalelosOperativosYPermiteSiNoExisten() {
    var niveles = mock(NivelEducativoRepositoryPort.class);
    var cursos = mock(GradoCursoRepositoryPort.class);
    var grupos = mock(ParaleloGrupoRepositoryPort.class);
    UUID nivelId = UUID.randomUUID();
    UUID cursoId = UUID.randomUUID();
    var nivel = NivelEducativo.activo(nivelId, "EGB", "Nivel", 1);
    var curso =
        new GradoCurso(
            cursoId, nivelId, new CodigoInstitucional("X"), "Curso", 1, EstadoCurso.ACTIVO);
    var comando =
        new ActualizarCursoCommand(cursoId, nivelId, "X", "Curso", 1, EstadoCurso.INACTIVO);
    when(cursos.buscar(cursoId)).thenReturn(Optional.of(curso));
    when(cursos.buscarParaActualizar(cursoId)).thenReturn(Optional.of(curso));
    when(niveles.buscarParaValidar(nivelId)).thenReturn(Optional.of(nivel));
    when(grupos.existeOperativoEnPeriodoVigente(cursoId)).thenReturn(true, false);
    when(cursos.actualizar(org.mockito.ArgumentMatchers.any())).thenReturn(1);
    TenantContext.set(UUID.randomUUID());
    try {
      var servicio = new ActualizarCursoService(cursos, niveles, grupos);
      assertThatThrownBy(() -> servicio.actualizar(comando))
          .isInstanceOf(DependenciasActivasException.class);
      assertThat(servicio.actualizar(comando).estado()).isEqualTo(EstadoCurso.INACTIVO);
    } finally {
      TenantContext.clear();
    }
  }
}

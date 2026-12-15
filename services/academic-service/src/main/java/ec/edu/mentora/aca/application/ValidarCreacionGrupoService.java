package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.ConsultarCursoActivoUseCase;
import ec.edu.mentora.aca.application.port.in.ValidarCreacionGrupoUseCase;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

public class ValidarCreacionGrupoService implements ValidarCreacionGrupoUseCase {
  private final PeriodoAcademicoRepositoryPort periodos;
  private final ConsultarCursoActivoUseCase cursos;

  public ValidarCreacionGrupoService(
      PeriodoAcademicoRepositoryPort periodos, ConsultarCursoActivoUseCase cursos) {
    this.periodos = periodos;
    this.cursos = cursos;
  }

  @Override
  @Transactional
  public void validar(UUID periodoId, UUID cursoId) {
    TenantContext.require();
    var periodo =
        periodos
            .buscarParaValidar(periodoId)
            .orElseThrow(() -> new RecursoAcademicoNoEncontradoException("academic period"));
    if (!periodo.permiteGestionDeGrupos()) {
      throw new EstadoAcademicoIncompatibleException(
          "Groups cannot be changed for a closed period");
    }
    cursos.obtenerActivo(cursoId);
  }
}

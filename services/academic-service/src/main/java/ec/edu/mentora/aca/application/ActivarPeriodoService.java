package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.ActivarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.domain.EstadoPeriodoAcademico;
import ec.edu.mentora.aca.domain.PeriodoAcademico;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

public class ActivarPeriodoService implements ActivarPeriodoUseCase {
  private final PeriodoAcademicoRepositoryPort periodos;

  public ActivarPeriodoService(PeriodoAcademicoRepositoryPort periodos) {
    this.periodos = periodos;
  }

  @Override
  @Transactional
  public PeriodoAcademico activar(UUID id) {
    TenantContext.require();
    PeriodoAcademico existente =
        periodos
            .buscar(id)
            .orElseThrow(() -> new RecursoAcademicoNoEncontradoException("academic period"));
    if (periodos.listar().stream()
        .anyMatch(
            periodo ->
                !periodo.id().equals(id) && periodo.estado() == EstadoPeriodoAcademico.ACTIVO)) {
      throw new ConflictoAcademicoException("This institution already has an active period");
    }
    PeriodoAcademico activo = existente.activar();
    if (periodos.actualizarSiPlanificado(activo) != 1) {
      throw new ConflictoAcademicoException("The academic period changed concurrently");
    }
    return activo;
  }
}

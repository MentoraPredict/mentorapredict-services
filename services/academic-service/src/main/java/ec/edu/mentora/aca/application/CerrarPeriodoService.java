package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.CerrarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.out.EventosAcademicosPort;
import ec.edu.mentora.aca.application.port.out.ParaleloGrupoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.domain.EstadoPeriodoAcademico;
import ec.edu.mentora.aca.domain.PeriodoAcademico;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

public class CerrarPeriodoService implements CerrarPeriodoUseCase {
  private final FinalizarPeriodo finalizador;
  private final EventosAcademicosPort eventos;

  public CerrarPeriodoService(
      PeriodoAcademicoRepositoryPort periodos,
      ParaleloGrupoRepositoryPort grupos,
      EventosAcademicosPort eventos) {
    this.finalizador = new FinalizarPeriodo(periodos, grupos);
    this.eventos = eventos;
  }

  @Override
  @Transactional
  public PeriodoAcademico ejecutar(UUID id, long versionEsperada) {
    PeriodoAcademico periodo =
        finalizador.ejecutar(id, versionEsperada, EstadoPeriodoAcademico.CERRADO);
    eventos.periodoCerrado(periodo);
    return periodo;
  }
}

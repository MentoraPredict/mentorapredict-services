package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.AnularPeriodoUseCase;
import ec.edu.mentora.aca.application.port.out.ParaleloGrupoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.domain.EstadoPeriodoAcademico;
import ec.edu.mentora.aca.domain.PeriodoAcademico;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

public class AnularPeriodoService implements AnularPeriodoUseCase {
  private final FinalizarPeriodo finalizador;

  public AnularPeriodoService(
      PeriodoAcademicoRepositoryPort periodos, ParaleloGrupoRepositoryPort grupos) {
    this.finalizador = new FinalizarPeriodo(periodos, grupos);
  }

  @Override
  @Transactional
  public PeriodoAcademico ejecutar(UUID id, long versionEsperada) {
    return finalizador.ejecutar(id, versionEsperada, EstadoPeriodoAcademico.ANULADO);
  }
}

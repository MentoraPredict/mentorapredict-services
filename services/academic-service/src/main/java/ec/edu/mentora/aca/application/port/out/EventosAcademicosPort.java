package ec.edu.mentora.aca.application.port.out;

import ec.edu.mentora.aca.domain.ParaleloGrupo;
import ec.edu.mentora.aca.domain.PeriodoAcademico;

/** Records integration candidates inside the current business transaction. */
public interface EventosAcademicosPort {
  void periodoActivado(PeriodoAcademico periodo);

  void periodoCerrado(PeriodoAcademico periodo);

  void paraleloCreado(ParaleloGrupo grupo);

  void capacidadActualizada(ParaleloGrupo grupo);
}

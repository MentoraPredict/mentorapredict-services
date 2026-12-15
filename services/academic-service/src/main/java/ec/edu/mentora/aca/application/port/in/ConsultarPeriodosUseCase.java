package ec.edu.mentora.aca.application.port.in;

import ec.edu.mentora.aca.domain.PeriodoAcademico;
import java.util.List;
import java.util.UUID;

public interface ConsultarPeriodosUseCase {
  PeriodoAcademico consultar(UUID id);

  List<PeriodoAcademico> listar();

  PaginaAcademica<PeriodoAcademico> pagina(SolicitudPagina solicitud);
}

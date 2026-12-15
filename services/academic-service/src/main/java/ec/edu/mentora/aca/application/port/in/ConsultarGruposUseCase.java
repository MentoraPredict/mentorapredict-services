package ec.edu.mentora.aca.application.port.in;

import ec.edu.mentora.aca.domain.ParaleloGrupo;
import java.util.List;
import java.util.UUID;

public interface ConsultarGruposUseCase {
  ParaleloGrupo consultar(UUID id);

  List<ParaleloGrupo> listar(UUID periodoId);

  List<ParaleloGrupo> listarTodos();

  PaginaAcademica<ParaleloGrupo> pagina(SolicitudPagina solicitud);

  PaginaAcademica<ParaleloGrupo> paginaPorPeriodo(UUID periodoId, SolicitudPagina solicitud);
}

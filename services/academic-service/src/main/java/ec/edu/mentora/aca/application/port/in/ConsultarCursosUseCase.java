package ec.edu.mentora.aca.application.port.in;

import ec.edu.mentora.aca.domain.GradoCurso;
import java.util.List;
import java.util.UUID;

public interface ConsultarCursosUseCase {
  GradoCurso consultar(UUID id);

  List<GradoCurso> listar(UUID nivelEducativoId);

  List<GradoCurso> listarTodos();

  PaginaAcademica<GradoCurso> pagina(SolicitudPagina solicitud);

  PaginaAcademica<GradoCurso> paginaPorNivel(UUID nivelId, SolicitudPagina solicitud);
}

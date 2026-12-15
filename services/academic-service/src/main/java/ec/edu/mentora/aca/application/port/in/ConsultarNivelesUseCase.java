package ec.edu.mentora.aca.application.port.in;

import ec.edu.mentora.aca.domain.NivelEducativo;
import java.util.List;

public interface ConsultarNivelesUseCase {
  List<NivelEducativo> listar();

  PaginaAcademica<NivelEducativo> pagina(SolicitudPagina solicitud);
}

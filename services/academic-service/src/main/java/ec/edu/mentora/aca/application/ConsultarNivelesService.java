package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.ConsultarNivelesUseCase;
import ec.edu.mentora.aca.application.port.in.PaginaAcademica;
import ec.edu.mentora.aca.application.port.in.SolicitudPagina;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.aca.domain.NivelEducativo;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.List;

public class ConsultarNivelesService implements ConsultarNivelesUseCase {
  private final NivelEducativoRepositoryPort niveles;

  public ConsultarNivelesService(NivelEducativoRepositoryPort niveles) {
    this.niveles = niveles;
  }

  @Override
  public List<NivelEducativo> listar() {
    TenantContext.require();
    return niveles.listar();
  }

  @Override
  public PaginaAcademica<NivelEducativo> pagina(SolicitudPagina solicitud) {
    TenantContext.require();
    return PaginasAcademicas.crear(niveles.pagina(solicitud), solicitud, NivelEducativo::id);
  }
}

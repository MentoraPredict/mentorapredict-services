package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.ConsultarCursoActivoUseCase;
import ec.edu.mentora.aca.application.port.out.GradoCursoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.aca.domain.GradoCurso;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

public class ConsultarCursoActivoService implements ConsultarCursoActivoUseCase {
  private final GradoCursoRepositoryPort cursos;
  private final NivelEducativoRepositoryPort niveles;

  public ConsultarCursoActivoService(
      GradoCursoRepositoryPort cursos, NivelEducativoRepositoryPort niveles) {
    this.cursos = cursos;
    this.niveles = niveles;
  }

  @Override
  @Transactional
  public GradoCurso obtenerActivo(UUID id) {
    TenantContext.require();
    GradoCurso curso =
        cursos
            .buscar(id)
            .orElseThrow(() -> new RecursoAcademicoNoEncontradoException("grade or course"));
    var nivel =
        niveles
            .buscarParaValidar(curso.nivelEducativoId())
            .orElseThrow(() -> new RecursoAcademicoNoEncontradoException("education level"));
    curso =
        cursos
            .buscarParaValidar(id)
            .orElseThrow(() -> new RecursoAcademicoNoEncontradoException("grade or course"));
    if (!curso.nivelEducativoId().equals(nivel.id())) {
      throw new CambioConcurrenteException("The course changed concurrently");
    }
    if (!curso.puedeRecibirGrupos() || !nivel.puedeRecibirCursos()) {
      throw new EstadoAcademicoIncompatibleException(
          "An inactive course or level cannot receive groups");
    }
    return curso;
  }
}

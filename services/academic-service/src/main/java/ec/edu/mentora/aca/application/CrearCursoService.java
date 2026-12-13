package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.CrearCursoCommand;
import ec.edu.mentora.aca.application.port.in.CrearCursoUseCase;
import ec.edu.mentora.aca.application.port.in.ValidarNivelActivoUseCase;
import ec.edu.mentora.aca.application.port.out.GradoCursoRepositoryPort;
import ec.edu.mentora.aca.domain.GradoCurso;
import ec.edu.mentora.platform.id.IdGenerator;
import org.springframework.transaction.annotation.Transactional;

public class CrearCursoService implements CrearCursoUseCase {
  private final ValidarNivelActivoUseCase validador;
  private final GradoCursoRepositoryPort cursos;
  private final IdGenerator ids;

  public CrearCursoService(
      ValidarNivelActivoUseCase validador, GradoCursoRepositoryPort cursos, IdGenerator ids) {
    this.validador = validador;
    this.cursos = cursos;
    this.ids = ids;
  }

  @Override
  @Transactional
  public GradoCurso crear(CrearCursoCommand command) {
    validador.validar(command.nivelEducativoId());
    GradoCurso curso =
        GradoCurso.activo(ids.newId(), command.nivelEducativoId(), command.datosDominio());
    cursos.guardar(curso);
    return curso;
  }
}

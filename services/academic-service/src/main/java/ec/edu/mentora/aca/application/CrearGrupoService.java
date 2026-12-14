package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.CrearGrupoCommand;
import ec.edu.mentora.aca.application.port.in.CrearGrupoUseCase;
import ec.edu.mentora.aca.application.port.in.ValidarCreacionGrupoUseCase;
import ec.edu.mentora.aca.application.port.out.EventosAcademicosPort;
import ec.edu.mentora.aca.application.port.out.ParaleloGrupoRepositoryPort;
import ec.edu.mentora.aca.domain.ParaleloGrupo;
import ec.edu.mentora.platform.id.IdGenerator;
import org.springframework.transaction.annotation.Transactional;

public class CrearGrupoService implements CrearGrupoUseCase {
  private final ParaleloGrupoRepositoryPort grupos;
  private final EventosAcademicosPort eventos;
  private final ValidarCreacionGrupoUseCase validador;
  private final IdGenerator ids;

  public CrearGrupoService(
      ParaleloGrupoRepositoryPort grupos,
      ValidarCreacionGrupoUseCase validador,
      IdGenerator ids,
      EventosAcademicosPort eventos) {
    this.grupos = grupos;
    this.validador = validador;
    this.ids = ids;
    this.eventos = eventos;
  }

  @Override
  @Transactional
  public ParaleloGrupo crear(CrearGrupoCommand command) {
    validador.validar(command.periodoAcademicoId(), command.gradoCursoId());
    ParaleloGrupo grupo =
        ParaleloGrupo.planificado(
            ids.newId(),
            command.periodoAcademicoId(),
            command.gradoCursoId(),
            command.datosDominio());
    grupos.guardar(grupo);
    eventos.paraleloCreado(grupo);
    return grupo;
  }
}

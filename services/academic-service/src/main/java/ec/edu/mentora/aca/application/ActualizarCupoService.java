package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.ActualizarCupoCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarCupoUseCase;
import ec.edu.mentora.aca.application.port.out.EventosAcademicosPort;
import ec.edu.mentora.aca.application.port.out.ParaleloGrupoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.domain.EstadoGrupo;
import ec.edu.mentora.aca.domain.ParaleloGrupo;
import java.util.Optional;
import org.springframework.transaction.annotation.Transactional;

public class ActualizarCupoService implements ActualizarCupoUseCase {
  private final ParaleloGrupoRepositoryPort grupos;
  private final EventosAcademicosPort eventos;
  private final BloqueoGrupo bloqueo;

  public ActualizarCupoService(
      ParaleloGrupoRepositoryPort grupos,
      PeriodoAcademicoRepositoryPort periodos,
      EventosAcademicosPort eventos) {
    this.grupos = grupos;
    this.eventos = eventos;
    this.bloqueo = new BloqueoGrupo(periodos, grupos);
  }

  @Override
  @Transactional
  public ParaleloGrupo actualizar(ActualizarCupoCommand command) {
    ParaleloGrupo grupo =
        bloqueo.bloquear(command.grupoId(), command.versionEsperada(), Optional.empty());
    if (grupo.estado() == EstadoGrupo.CERRADO) {
      throw new EstadoGrupoIncompatibleException();
    }
    ParaleloGrupo actualizado = grupo.actualizarCupo(command.capacidad());
    if (grupos.actualizarCupo(grupo.id(), command.capacidad(), command.versionEsperada()) != 1) {
      throw new VersionGrupoObsoletaException();
    }
    eventos.capacidadActualizada(actualizado);
    return actualizado;
  }
}

package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.ActualizarCupoCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarCupoUseCase;
import ec.edu.mentora.aca.application.port.out.ParaleloGrupoRepositoryPort;
import ec.edu.mentora.aca.domain.ParaleloGrupo;
import ec.edu.mentora.platform.tenant.TenantContext;
import org.springframework.transaction.annotation.Transactional;

public class ActualizarCupoService implements ActualizarCupoUseCase {
  private final ParaleloGrupoRepositoryPort grupos;

  public ActualizarCupoService(ParaleloGrupoRepositoryPort grupos) {
    this.grupos = grupos;
  }

  @Override
  @Transactional
  public ParaleloGrupo actualizar(ActualizarCupoCommand command) {
    TenantContext.require();
    ParaleloGrupo grupo =
        grupos
            .buscar(command.grupoId())
            .orElseThrow(() -> new RecursoAcademicoNoEncontradoException("parallel or group"));
    if (grupo.version() != command.versionEsperada()) {
      throw new ConflictoAcademicoException("The group capacity changed concurrently");
    }
    ParaleloGrupo actualizado = grupo.actualizarCupo(command.capacidad());
    if (grupos.actualizarCupo(grupo.id(), command.capacidad(), command.versionEsperada()) != 1) {
      throw new ConflictoAcademicoException("The group capacity changed concurrently");
    }
    return actualizado;
  }
}

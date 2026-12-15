package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.CerrarGrupoUseCase;
import ec.edu.mentora.aca.application.port.out.ParaleloGrupoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.domain.EstadoGrupo;
import ec.edu.mentora.aca.domain.ParaleloGrupo;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

public class CerrarGrupoService implements CerrarGrupoUseCase {
  private final BloqueoGrupo bloqueo;
  private final ParaleloGrupoRepositoryPort grupos;

  public CerrarGrupoService(
      PeriodoAcademicoRepositoryPort periodos, ParaleloGrupoRepositoryPort grupos) {
    this.bloqueo = new BloqueoGrupo(periodos, grupos);
    this.grupos = grupos;
  }

  @Override
  @Transactional
  public ParaleloGrupo ejecutar(UUID id, long versionEsperada) {
    ParaleloGrupo grupo = bloqueo.bloquear(id, versionEsperada, Optional.empty());
    if (grupo.estado() != EstadoGrupo.PLANIFICADO || grupo.cupo().ocupados() != 0) {
      throw new EstadoGrupoIncompatibleException();
    }
    ParaleloGrupo cerrado = grupo.cerrarPlanificado();
    if (grupos.cambiarEstado(id, EstadoGrupo.PLANIFICADO, EstadoGrupo.CERRADO, versionEsperada)
        != 1) {
      throw new VersionGrupoObsoletaException();
    }
    return cerrado;
  }
}

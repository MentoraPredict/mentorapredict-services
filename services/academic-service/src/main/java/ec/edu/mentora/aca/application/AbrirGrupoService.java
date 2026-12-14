package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.AbrirGrupoUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarCursoActivoUseCase;
import ec.edu.mentora.aca.application.port.out.ParaleloGrupoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.aca.domain.EstadoGrupo;
import ec.edu.mentora.aca.domain.ParaleloGrupo;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

public class AbrirGrupoService implements AbrirGrupoUseCase {
  private final BloqueoGrupo bloqueo;
  private final ParaleloGrupoRepositoryPort grupos;
  private final ConsultarCursoActivoUseCase cursos;

  public AbrirGrupoService(
      PeriodoAcademicoRepositoryPort periodos,
      ParaleloGrupoRepositoryPort grupos,
      ConsultarCursoActivoUseCase cursos) {
    this.bloqueo = new BloqueoGrupo(periodos, grupos);
    this.grupos = grupos;
    this.cursos = cursos;
  }

  @Override
  @Transactional
  public ParaleloGrupo ejecutar(UUID id, long versionEsperada) {
    ParaleloGrupo grupo = bloqueo.bloquear(id, versionEsperada, Optional.of(cursos));
    if (grupo.estado() != EstadoGrupo.PLANIFICADO) {
      throw new EstadoGrupoIncompatibleException();
    }
    ParaleloGrupo abierto = grupo.abrir();
    if (grupos.cambiarEstado(id, EstadoGrupo.PLANIFICADO, EstadoGrupo.ABIERTO, versionEsperada)
        != 1) {
      throw new VersionGrupoObsoletaException();
    }
    return abierto;
  }
}

package ec.edu.mentora.aca.application.port.out;

import ec.edu.mentora.aca.domain.PeriodoAcademico;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for academic periods. */
public interface PeriodoAcademicoRepositoryPort {
  void guardar(PeriodoAcademico periodo);

  Optional<PeriodoAcademico> buscar(UUID id);

  /** Requires a transaction; holds a shared row lock until it completes. */
  Optional<PeriodoAcademico> buscarParaValidar(UUID id);

  List<PeriodoAcademico> listar();

  int actualizarSiPlanificado(PeriodoAcademico periodo, long versionEsperada);

  int activarSiPlanificado(UUID id, long versionEsperada);
}

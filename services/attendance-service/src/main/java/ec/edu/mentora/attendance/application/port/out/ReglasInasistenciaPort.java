package ec.edu.mentora.attendance.application.port.out;

import ec.edu.mentora.attendance.domain.ReglaInasistencia;
import java.util.Optional;

/** Persistence of the absence rules of the institution. */
public interface ReglasInasistenciaPort {

  /** The stored rules, or empty when the institution still uses the defaults. */
  Optional<ReglaInasistencia> buscar();

  /** Stores the rules when the expected version matches; otherwise a conflict is raised. */
  ReglaInasistencia guardar(ReglaInasistencia regla, long versionEsperada);
}

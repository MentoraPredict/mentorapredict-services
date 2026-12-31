package ec.edu.mentora.assignment.application.port.out;

import ec.edu.mentora.assignment.domain.ZonaHorariaInstitucion;

/** Output port that exposes the configured institution time zone. */
public interface ZonaHorariaProvider {

  ZonaHorariaInstitucion actual();
}

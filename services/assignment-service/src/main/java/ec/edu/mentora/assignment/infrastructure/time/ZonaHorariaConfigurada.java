package ec.edu.mentora.assignment.infrastructure.time;

import ec.edu.mentora.assignment.application.port.out.ZonaHorariaProvider;
import ec.edu.mentora.assignment.domain.ZonaHorariaInstitucion;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Exposes the configured institution time zone, {@code America/Guayaquil} by default. */
@Component
public class ZonaHorariaConfigurada implements ZonaHorariaProvider {

  private final ZonaHorariaInstitucion zona;

  public ZonaHorariaConfigurada(
      @Value("${mentora.assignment.institution-time-zone:America/Guayaquil}")
          String identificador) {
    this.zona = ZonaHorariaInstitucion.de(identificador);
  }

  @Override
  public ZonaHorariaInstitucion actual() {
    return zona;
  }
}

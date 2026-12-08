package ec.edu.mentora.sample.application.port.out;

import ec.edu.mentora.sample.domain.Muestra;
import ec.edu.mentora.sample.domain.event.MuestraRegistrada;
import java.util.Optional;

/** Output port: how the application reads and stores samples, without knowing the database. */
public interface MuestraRepositoryPort {

  /** Finds a sample by its identifier. */
  Optional<Muestra> buscarPorId(String id);

  /** Stores the sample and, on first creation, records its event in the same unit of work. */
  void guardar(Muestra muestra, MuestraRegistrada evento);
}

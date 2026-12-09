package ec.edu.mentora.peo;

import static org.mockito.Mockito.mock;

import ec.edu.mentora.peo.application.RegistroPerfiles;
import ec.edu.mentora.peo.application.evento.PublicadorEventosPeo;
import ec.edu.mentora.peo.application.port.out.PerfilesRepositoryPort;
import java.util.UUID;

/** Shared mocks and a stable person ID for profile registration use cases. */
abstract class ContextoRegistroPerfiles {
  private final PerfilesRepositoryPort repositorio = mock(PerfilesRepositoryPort.class);
  private final PublicadorEventosPeo eventos = mock(PublicadorEventosPeo.class);
  private final RegistroPerfiles registro = new RegistroPerfiles(repositorio, eventos);
  private final UUID persona = UUID.fromString("018f0000-0000-7000-8000-000000000001");

  PerfilesRepositoryPort repositorio() {
    return repositorio;
  }

  PublicadorEventosPeo eventos() {
    return eventos;
  }

  RegistroPerfiles registro() {
    return registro;
  }

  UUID persona() {
    return persona;
  }
}

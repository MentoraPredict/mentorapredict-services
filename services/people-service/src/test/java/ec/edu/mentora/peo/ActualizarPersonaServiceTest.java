package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ec.edu.mentora.peo.application.ActualizarPersonaService;
import ec.edu.mentora.peo.application.evento.PublicadorEventosPeo;
import ec.edu.mentora.peo.application.port.out.PersonaCommandsPort;
import ec.edu.mentora.peo.application.port.out.PersonaQueriesPort;
import ec.edu.mentora.peo.domain.PersonaNoEncontradaException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ActualizarPersonaServiceTest {
  @Test
  void actualizarPersonaInexistenteLanzaErrorDeDominio() {
    UUID id = UUID.randomUUID();
    PersonaQueriesPort consultas = mock(PersonaQueriesPort.class);
    PersonaCommandsPort comandos = mock(PersonaCommandsPort.class);
    when(consultas.buscar(id)).thenReturn(Optional.empty());

    assertThatThrownBy(
            () ->
                new ActualizarPersonaService(comandos, consultas, mock(PublicadorEventosPeo.class))
                    .actualizar(id, new byte[] {3}))
        .isInstanceOf(PersonaNoEncontradaException.class);
  }
}

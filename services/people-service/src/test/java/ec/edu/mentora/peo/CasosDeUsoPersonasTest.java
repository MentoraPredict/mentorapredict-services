package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.peo.application.ActualizarPersonaService;
import ec.edu.mentora.peo.application.PersonaResumen;
import ec.edu.mentora.peo.application.RegistrarPersonaService;
import ec.edu.mentora.peo.application.evento.PublicadorEventosPeo;
import ec.edu.mentora.peo.application.port.out.PersonaCommandsPort;
import ec.edu.mentora.peo.application.port.out.PersonaQueriesPort;
import ec.edu.mentora.peo.domain.DatosPersonalesCifrados;
import ec.edu.mentora.peo.domain.EstadoPersona;
import ec.edu.mentora.peo.domain.PersonaNoEncontradaException;
import ec.edu.mentora.platform.id.IdGenerator;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CasosDeUsoPersonasTest {
  @Test
  void crearPersonaGuardaDatosCifradosYDevuelveResumenMinimo() {
    UUID id = UUID.randomUUID();
    PersonaCommandsPort comandos = org.mockito.Mockito.mock(PersonaCommandsPort.class);
    IdGenerator ids = org.mockito.Mockito.mock(IdGenerator.class);
    PublicadorEventosPeo eventos = org.mockito.Mockito.mock(PublicadorEventosPeo.class);
    when(ids.newId()).thenReturn(id);

    PersonaResumen creada =
        new RegistrarPersonaService(comandos, ids, eventos).crear(new byte[] {1, 2});

    assertThat(creada.id()).isEqualTo(id);
    assertThat(creada.roles()).isEmpty();
    verify(comandos)
        .crear(
            new ec.edu.mentora.peo.domain.Persona(
                id, new DatosPersonalesCifrados(new byte[] {1, 2}), EstadoPersona.ACTIVA));
  }

  @Test
  void actualizarPersonaInexistenteLanzaErrorDeDominio() {
    UUID id = UUID.randomUUID();
    PersonaQueriesPort consultas = org.mockito.Mockito.mock(PersonaQueriesPort.class);
    PersonaCommandsPort comandos = org.mockito.Mockito.mock(PersonaCommandsPort.class);
    when(consultas.buscar(id)).thenReturn(Optional.empty());

    assertThatThrownBy(
            () ->
                new ActualizarPersonaService(
                        comandos, consultas, org.mockito.Mockito.mock(PublicadorEventosPeo.class))
                    .actualizar(id, new byte[] {3}))
        .isInstanceOf(PersonaNoEncontradaException.class);
  }
}

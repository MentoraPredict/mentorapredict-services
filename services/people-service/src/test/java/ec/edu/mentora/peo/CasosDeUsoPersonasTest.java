package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.assertArg;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.peo.application.PersonaResumen;
import ec.edu.mentora.peo.application.RegistrarPersonaService;
import ec.edu.mentora.peo.application.evento.PublicadorEventosPeo;
import ec.edu.mentora.peo.application.port.out.PersonaCommandsPort;
import ec.edu.mentora.platform.id.IdGenerator;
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
            assertArg(
                persona -> {
                  assertThat(persona.id()).isEqualTo(id);
                  assertThat(persona.datos().valor()).containsExactly(1, 2);
                  assertThat(persona.estado().name()).isEqualTo("ACTIVA");
                }));
  }
}

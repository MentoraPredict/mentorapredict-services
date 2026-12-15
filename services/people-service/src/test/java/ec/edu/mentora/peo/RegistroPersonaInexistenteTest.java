package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.peo.application.RegistrarPerfilDocenteService;
import ec.edu.mentora.peo.application.RegistrarPerfilEstudianteService;
import ec.edu.mentora.peo.application.RegistrarPerfilRepresentanteService;
import ec.edu.mentora.peo.application.port.in.ConsultarPersonasUseCase;
import ec.edu.mentora.peo.domain.PersonaNoEncontradaException;
import org.junit.jupiter.api.Test;

class RegistroPersonaInexistenteTest extends ContextoRegistroPerfiles {

  @Test
  void personaInexistenteImpideCualquierRegistro() {
    ConsultarPersonasUseCase personas = mock(ConsultarPersonasUseCase.class);
    when(personas.consultar(persona())).thenThrow(new PersonaNoEncontradaException(persona()));

    assertThatThrownBy(
            () -> new RegistrarPerfilDocenteService(personas, registro()).registrar(persona(), "D"))
        .isInstanceOf(PersonaNoEncontradaException.class);
    assertThatThrownBy(
            () ->
                new RegistrarPerfilEstudianteService(personas, registro())
                    .registrar(persona(), "E"))
        .isInstanceOf(PersonaNoEncontradaException.class);
    assertThatThrownBy(
            () ->
                new RegistrarPerfilRepresentanteService(personas, registro()).registrar(persona()))
        .isInstanceOf(PersonaNoEncontradaException.class);
    verifyNoInteractions(repositorio(), eventos());
  }
}

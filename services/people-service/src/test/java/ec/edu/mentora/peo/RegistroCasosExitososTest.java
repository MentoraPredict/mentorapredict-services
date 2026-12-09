package ec.edu.mentora.peo;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.peo.application.PersonaResumen;
import ec.edu.mentora.peo.application.RegistrarPerfilDocenteService;
import ec.edu.mentora.peo.application.RegistrarPerfilEstudianteService;
import ec.edu.mentora.peo.application.RegistrarPerfilRepresentanteService;
import ec.edu.mentora.peo.application.port.in.ConsultarPersonasUseCase;
import ec.edu.mentora.peo.domain.EstadoPersona;
import ec.edu.mentora.peo.domain.PerfilDocente;
import ec.edu.mentora.peo.domain.PerfilEstudiante;
import ec.edu.mentora.peo.domain.PerfilRepresentante;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RegistroCasosExitososTest extends ContextoRegistroPerfiles {

  @Test
  void casosDeUsoConsultanPersonaYRegistranCadaPerfil() {
    ConsultarPersonasUseCase personas = mock(ConsultarPersonasUseCase.class);
    when(personas.consultar(persona()))
        .thenReturn(new PersonaResumen(persona(), EstadoPersona.ACTIVA, Set.of()));

    new RegistrarPerfilDocenteService(personas, registro()).registrar(persona(), "DOC-1");
    new RegistrarPerfilEstudianteService(personas, registro()).registrar(persona(), "EST-1");
    new RegistrarPerfilRepresentanteService(personas, registro()).registrar(persona());

    verify(repositorio()).guardar(PerfilDocente.registrar(persona(), "DOC-1"));
    verify(repositorio()).guardar(PerfilEstudiante.registrar(persona(), "EST-1"));
    verify(repositorio()).guardar(PerfilRepresentante.registrar(persona()));
    verify(eventos()).perfilDocenteRegistrado(persona(), "ACTIVO");
    verify(eventos()).perfilEstudianteRegistrado(persona(), "ACTIVO");
    verify(eventos()).perfilRepresentanteRegistrado(persona(), "ACTIVO");
  }
}

package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.peo.application.PersonaResumen;
import ec.edu.mentora.peo.application.RegistrarPerfilDocenteService;
import ec.edu.mentora.peo.application.RegistrarPerfilEstudianteService;
import ec.edu.mentora.peo.application.RegistrarPerfilRepresentanteService;
import ec.edu.mentora.peo.application.RegistroPerfiles;
import ec.edu.mentora.peo.application.evento.PublicadorEventosPeo;
import ec.edu.mentora.peo.application.port.in.ConsultarPersonasUseCase;
import ec.edu.mentora.peo.application.port.out.PerfilesRepositoryPort;
import ec.edu.mentora.peo.domain.EstadoPersona;
import ec.edu.mentora.peo.domain.PerfilDocente;
import ec.edu.mentora.peo.domain.PerfilEstudiante;
import ec.edu.mentora.peo.domain.PerfilRepresentante;
import ec.edu.mentora.peo.domain.PersonaNoEncontradaException;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RegistroPerfilesTest {
  private final PerfilesRepositoryPort repositorio = mock(PerfilesRepositoryPort.class);
  private final PublicadorEventosPeo eventos = mock(PublicadorEventosPeo.class);
  private final RegistroPerfiles registro = new RegistroPerfiles(repositorio, eventos);
  private final UUID persona = UUID.fromString("018f0000-0000-7000-8000-000000000001");

  @Test
  void guardaYPublicaCadaTipoEnOrden() {
    PerfilDocente docente = PerfilDocente.registrar(persona, "DOC-1");
    PerfilEstudiante estudiante = PerfilEstudiante.registrar(persona, "EST-1");
    PerfilRepresentante representante = PerfilRepresentante.registrar(persona);
    registro.registrar(docente);
    registro.registrar(estudiante);
    registro.registrar(representante);

    var orden = inOrder(repositorio, eventos);
    orden.verify(repositorio).guardar(docente);
    orden.verify(eventos).perfilDocenteRegistrado(persona, "ACTIVO");
    orden.verify(repositorio).guardar(estudiante);
    orden.verify(eventos).perfilEstudianteRegistrado(persona, "ACTIVO");
    orden.verify(repositorio).guardar(representante);
    orden.verify(eventos).perfilRepresentanteRegistrado(persona, "ACTIVO");
    orden.verifyNoMoreInteractions();
  }

  @Test
  void noPublicaCuandoFallaLaPersistencia() {
    PerfilEstudiante perfil = PerfilEstudiante.registrar(persona, "EST-1");
    doThrow(new IllegalStateException("synthetic failure")).when(repositorio).guardar(perfil);
    assertThatThrownBy(() -> registro.registrar(perfil)).isInstanceOf(IllegalStateException.class);
    verifyNoInteractions(eventos);
  }

  @Test
  void casosDeUsoConsultanPersonaYRegistranCadaPerfil() {
    ConsultarPersonasUseCase personas = mock(ConsultarPersonasUseCase.class);
    when(personas.consultar(persona))
        .thenReturn(new PersonaResumen(persona, EstadoPersona.ACTIVA, Set.of()));

    new RegistrarPerfilDocenteService(personas, registro).registrar(persona, "DOC-1");
    new RegistrarPerfilEstudianteService(personas, registro).registrar(persona, "EST-1");
    new RegistrarPerfilRepresentanteService(personas, registro).registrar(persona);

    verify(repositorio).guardar(PerfilDocente.registrar(persona, "DOC-1"));
    verify(repositorio).guardar(PerfilEstudiante.registrar(persona, "EST-1"));
    verify(repositorio).guardar(PerfilRepresentante.registrar(persona));
    verify(eventos).perfilDocenteRegistrado(persona, "ACTIVO");
    verify(eventos).perfilEstudianteRegistrado(persona, "ACTIVO");
    verify(eventos).perfilRepresentanteRegistrado(persona, "ACTIVO");
  }

  @Test
  void personaInexistenteImpideCualquierRegistro() {
    ConsultarPersonasUseCase personas = mock(ConsultarPersonasUseCase.class);
    when(personas.consultar(persona)).thenThrow(new PersonaNoEncontradaException(persona));

    assertThatThrownBy(
            () -> new RegistrarPerfilDocenteService(personas, registro).registrar(persona, "D"))
        .isInstanceOf(PersonaNoEncontradaException.class);
    assertThatThrownBy(
            () -> new RegistrarPerfilEstudianteService(personas, registro).registrar(persona, "E"))
        .isInstanceOf(PersonaNoEncontradaException.class);
    assertThatThrownBy(
            () -> new RegistrarPerfilRepresentanteService(personas, registro).registrar(persona))
        .isInstanceOf(PersonaNoEncontradaException.class);
    verifyNoInteractions(repositorio, eventos);
  }
}

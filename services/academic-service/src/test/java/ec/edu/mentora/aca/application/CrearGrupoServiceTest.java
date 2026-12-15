package ec.edu.mentora.aca.application;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import ec.edu.mentora.aca.application.port.in.CrearGrupoCommand;
import ec.edu.mentora.aca.application.port.in.ValidarCreacionGrupoUseCase;
import ec.edu.mentora.aca.application.port.out.EventosAcademicosPort;
import ec.edu.mentora.aca.application.port.out.ParaleloGrupoRepositoryPort;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CrearGrupoServiceTest {
  private static final UUID GROUP_ID = UUID.fromString("018f0000-0000-7000-8000-000000000012");
  private static final UUID PERIOD_ID = UUID.fromString("018f0000-0000-7000-8000-000000000013");
  private static final UUID COURSE_ID = UUID.fromString("018f0000-0000-7000-8000-000000000014");

  @Test
  void validaLaEstructuraAntesDePersistirElGrupo() {
    ParaleloGrupoRepositoryPort grupos = mock(ParaleloGrupoRepositoryPort.class);
    ValidarCreacionGrupoUseCase validador = mock(ValidarCreacionGrupoUseCase.class);

    var result =
        new CrearGrupoService(grupos, validador, () -> GROUP_ID, mock(EventosAcademicosPort.class))
            .crear(new CrearGrupoCommand(PERIOD_ID, COURSE_ID, "A", 30));

    verify(validador).validar(PERIOD_ID, COURSE_ID);
    verify(grupos).guardar(result);
  }
}

package ec.edu.mentora.classroom.application.proyeccion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import ec.edu.mentora.classroom.application.evento.ConsumidorAul;
import ec.edu.mentora.classroom.application.evento.EventoCabecera;
import ec.edu.mentora.classroom.application.evento.PersonaActualizada;
import ec.edu.mentora.classroom.application.port.out.PersonaProyeccion;
import ec.edu.mentora.classroom.application.port.out.RegistroEventos;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class ProyectarPersonaTest {

  private static final UUID EVENT = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID PERSONA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000b1");
  private static final String CORRELATION = "corr-2026-0001";

  private final RegistroEventos registro = mock(RegistroEventos.class);
  private final PersonaProyeccion proyeccion = mock(PersonaProyeccion.class);
  private final ProyectarPersona handler = new ProyectarPersona(registro, proyeccion);
  private final EventoCabecera cabecera =
      new EventoCabecera(
          EVENT, "PersonaActualizada", TENANT, CORRELATION, Instant.parse("2026-09-01T12:00:00Z"));

  @Test
  void projectsOnceAndLogsBothIdentifiers() {
    when(registro.registrar(cabecera, ConsumidorAul.PERSONA)).thenReturn(true);
    ListAppender<ILoggingEvent> appender = attach();
    try {
      assertThat(handler.aplicar(cabecera, new PersonaActualizada(PERSONA, "Ana Torres", 3)))
          .isTrue();

      verify(proyeccion).guardar(new PersonaProyectada(PERSONA, "Ana Torres", 3));
      assertThat(appender.list)
          .anySatisfy(
              evento ->
                  assertThat(evento.getFormattedMessage())
                      .contains(EVENT.toString())
                      .contains(CORRELATION));
    } finally {
      detach(appender);
    }
  }

  @Test
  void aDuplicateEventTouchesNoProjection() {
    when(registro.registrar(cabecera, ConsumidorAul.PERSONA)).thenReturn(false);

    assertThat(handler.aplicar(cabecera, new PersonaActualizada(PERSONA, "Ana Torres", 3)))
        .isFalse();

    verifyNoInteractions(proyeccion);
  }

  private static ListAppender<ILoggingEvent> attach() {
    Logger logger = (Logger) LoggerFactory.getLogger(ProyectarPersona.class);
    ListAppender<ILoggingEvent> appender = new ListAppender<>();
    appender.start();
    logger.addAppender(appender);
    return appender;
  }

  private static void detach(ListAppender<ILoggingEvent> appender) {
    ((Logger) LoggerFactory.getLogger(ProyectarPersona.class)).detachAppender(appender);
  }
}

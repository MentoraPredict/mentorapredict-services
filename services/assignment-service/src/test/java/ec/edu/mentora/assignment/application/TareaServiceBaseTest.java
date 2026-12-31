package ec.edu.mentora.assignment.application;

import ec.edu.mentora.assignment.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.assignment.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.testing.FixedClockProvider;
import ec.edu.mentora.testing.SequentialIdGenerator;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;

/** Shared collaborators and fixtures of the assignment service tests. */
@SuppressWarnings({"NullAway", "checkstyle:ClassFanOutComplexity", "checkstyle:VisibilityModifier"})
abstract class TareaServiceBaseTest {

  static final UUID TENANT = id(1);
  static final UUID AULA = id(10);
  static final UUID OTRA_AULA = id(11);
  static final UUID UNIDAD = id(20);
  static final UUID OTRA_UNIDAD = id(21);
  static final UUID DOCENTE = id(30);
  static final UUID OTRO_DOCENTE = id(31);
  static final UUID ESTUDIANTE = id(32);
  static final UUID ADMINISTRADOR = id(33);
  static final Instant ANTES = Instant.parse("2026-09-01T12:00:00Z");
  static final Instant AHORA = Instant.parse("2026-09-02T12:00:00Z");
  static final Instant VENCE = Instant.parse("2026-09-10T02:00:00Z");

  final TareaEnMemoria tareas = new TareaEnMemoria();
  final ProyeccionesEnMemoria proyecciones = new ProyeccionesEnMemoria();
  final IdempotenciaEnMemoria idempotencia = new IdempotenciaEnMemoria();
  final OutboxEnMemoria outbox = new OutboxEnMemoria();
  final FixedClockProvider reloj = new FixedClockProvider(ANTES);
  final SequentialIdGenerator ids = new SequentialIdGenerator();
  final AccesoAsignatura acceso = new AccesoAsignatura(proyecciones);
  final EventosTarea eventos = new EventosTarea(ids);
  final TareaService servicio =
      new TareaService(tareas, idempotencia, outbox, eventos, acceso, reloj, ids);

  @BeforeEach
  void preparar() {
    proyecciones.aulaConTitular(AULA, DOCENTE);
    proyecciones.unidadEnAula(UNIDAD, AULA, ANTES);
  }

  CrearTareaCommand comando(boolean borrador) {
    return new CrearTareaCommand(
        AULA,
        UNIDAD,
        "Ensayo 1",
        "Escriba un ensayo de 500 palabras",
        new BigDecimal("10"),
        VENCE,
        false,
        borrador,
        null);
  }

  static CrearTareaCommand comandoEnAula(UUID aulaId) {
    return new CrearTareaCommand(
        aulaId, null, "Ensayo", null, new BigDecimal("10"), VENCE, false, true, null);
  }

  static CriterioRubricaCommand criterio(String descripcion, String porcentaje) {
    return new CriterioRubricaCommand(descripcion, new BigDecimal(porcentaje));
  }

  static Actor docente() {
    return actor(DOCENTE, Rol.DOCENTE);
  }

  static Actor admin() {
    return actor(ADMINISTRADOR, Rol.ADMINISTRADOR);
  }

  static Actor actor(UUID actorId, Rol rol) {
    return new Actor(actorId, TENANT, Set.of(rol));
  }

  static UUID id(long value) {
    return new UUID(0L, value);
  }
}

package ec.edu.mentora.assignment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.assignment.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.assignment.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.assignment.application.port.out.OutboxEvent;
import ec.edu.mentora.assignment.domain.EstadoTarea;
import ec.edu.mentora.assignment.domain.Tarea;
import ec.edu.mentora.platform.error.ConflictException;
import ec.edu.mentora.platform.error.NotFoundException;
import ec.edu.mentora.platform.error.ValidationException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/** Creation, visibility, edition, idempotency and publication of assignments. */
@SuppressWarnings({"NullAway", "checkstyle:ClassFanOutComplexity"})
class TareaServiceTest extends TareaServiceBaseTest {

  @Test
  void theTitularTeacherCreatesAPublishedAssignmentByDefaultAndEmitsTareaPublicada() {
    ResultadoTarea resultado = servicio.crear(comando(false), "clave-1", docente());

    Tarea tarea = resultado.tarea();
    assertThat(resultado.creado()).isTrue();
    assertThat(tarea.estado()).isEqualTo(EstadoTarea.PUBLICADA);
    assertThat(tarea.publicadaEn()).isEqualTo(ANTES);
    assertThat(tarea.publicadaPor()).isEqualTo(DOCENTE);
    assertThat(tarea.creadaPor()).isEqualTo(DOCENTE);
    assertThat(tarea.version()).isEqualTo(1);
    assertThat(tarea.tenantId()).isEqualTo(TENANT);
    assertThat(tareas.guardadas).containsEntry(tarea.id(), tarea);
    assertThat(outbox.eventos).hasSize(1);

    OutboxEvent evento = outbox.eventos.get(0);
    assertThat(evento.tenantId()).isEqualTo(TENANT);
    assertThat(evento.agregadoTipo()).isEqualTo("Tarea");
    assertThat(evento.agregadoId()).isEqualTo(tarea.id());
    assertThat(evento.claveParticion()).isEqualTo(AULA);
    assertThat(evento.tipo()).isEqualTo("TareaPublicada");
    assertThat(evento.topico()).isEqualTo("mp.asg.tarea.v1");
    assertThat(evento.ocurridoEn()).isEqualTo(ANTES);
    assertThat(evento.datos())
        .containsEntry("tareaId", tarea.id())
        .containsEntry("aulaId", AULA)
        .containsEntry("unidadId", UNIDAD)
        .containsEntry("puntajeMaximo", "10.00")
        .containsEntry("venceEn", VENCE.toEpochMilli())
        .containsEntry("publicadaEn", ANTES.toEpochMilli())
        .containsEntry("permiteEntregaTardia", false)
        .doesNotContainKeys("titulo", "descripcion", "rubrica");
  }

  @Test
  void aDraftIsHiddenFromStudentsAndOtherTeachersUntilTheTitularPublishesIt() {
    ResultadoTarea creado = servicio.crear(comando(true), "borrador-1", docente());
    Tarea borrador = creado.tarea();

    assertThat(borrador.estado()).isEqualTo(EstadoTarea.BORRADOR);
    assertThat(borrador.version()).isZero();
    assertThat(borrador.publicadaEn()).isNull();
    assertThat(outbox.eventos).isEmpty();

    assertThat(servicio.obtener(borrador.id(), docente())).isEqualTo(borrador);
    assertThat(servicio.listar(AULA, null, null, docente())).containsExactly(borrador);

    Actor estudiante = actor(ESTUDIANTE, Rol.ESTUDIANTE);
    Actor otroDocente = actor(OTRO_DOCENTE, Rol.DOCENTE);
    assertThat(servicio.listar(AULA, null, null, estudiante)).isEmpty();
    assertThat(servicio.listar(AULA, null, EstadoTarea.BORRADOR, estudiante)).isEmpty();
    assertThat(servicio.listar(AULA, null, null, otroDocente)).isEmpty();
    assertThatThrownBy(() -> servicio.obtener(borrador.id(), estudiante))
        .isInstanceOfSatisfying(
            NotFoundException.class,
            error -> assertThat(error.code()).isEqualTo("ASG-TAREA-NO-ENCONTRADA"));
    assertThatThrownBy(() -> servicio.obtener(borrador.id(), otroDocente))
        .isInstanceOf(NotFoundException.class);

    assertThatThrownBy(() -> servicio.publicar(borrador.id(), 0, "p-1", estudiante))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> servicio.publicar(borrador.id(), 0, "p-2", otroDocente))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> servicio.publicar(borrador.id(), 0, "p-3", admin()))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(outbox.eventos).isEmpty();

    reloj.set(AHORA);
    ResultadoTarea publicado = servicio.publicar(borrador.id(), 0, "p-4", docente());

    assertThat(publicado.creado()).isTrue();
    assertThat(publicado.tarea().estado()).isEqualTo(EstadoTarea.PUBLICADA);
    assertThat(publicado.tarea().publicadaEn()).isEqualTo(AHORA);
    assertThat(publicado.tarea().publicadaPor()).isEqualTo(DOCENTE);
    assertThat(publicado.tarea().version()).isEqualTo(1);
    assertThat(outbox.eventos).hasSize(1);
    assertThat(servicio.obtener(borrador.id(), estudiante).estado())
        .isEqualTo(EstadoTarea.PUBLICADA);
    assertThat(servicio.listar(AULA, null, null, estudiante)).hasSize(1);
    assertThat(servicio.listar(AULA, null, EstadoTarea.BORRADOR, estudiante)).isEmpty();
  }

  @Test
  void publishingAnAlreadyPublishedAssignmentIsAConflict() {
    ResultadoTarea creado = servicio.crear(comando(false), "c1", docente());
    Tarea publicada = creado.tarea();

    assertThatThrownBy(
            () -> servicio.publicar(publicada.id(), publicada.version(), null, docente()))
        .isInstanceOfSatisfying(
            ConflictException.class,
            error -> {
              assertThat(error.code()).isEqualTo("ASG-TAREA-YA-PUBLICADA");
              assertThat(error.getMessage()).contains("publicada");
            });
    assertThat(outbox.eventos).hasSize(1);
  }

  @Test
  void onlyTheTitularTeacherCreatesAssignments() {
    assertThatThrownBy(
            () -> servicio.crear(comando(false), "c1", actor(ESTUDIANTE, Rol.ESTUDIANTE)))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> servicio.crear(comando(false), "c2", actor(OTRO_DOCENTE, Rol.DOCENTE)))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> servicio.crear(comando(false), "c3", admin()))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(
            () -> servicio.crear(comandoEnAula(OTRA_AULA), "c4", actor(OTRO_DOCENTE, Rol.DOCENTE)))
        .isInstanceOfSatisfying(
            NotFoundException.class,
            error -> assertThat(error.code()).isEqualTo("ASG-AULA-NO-ENCONTRADA"));
    assertThat(tareas.guardadas).isEmpty();
    assertThat(outbox.eventos).isEmpty();
  }

  @Test
  void aClosedClassroomRejectsCreatingEditingAndPublishingButAllowsReads() {
    Tarea borrador = servicio.crear(comando(true), null, docente()).tarea();
    Tarea publicada = servicio.crear(comando(false), null, docente()).tarea();
    int eventosAntes = outbox.eventos.size();
    proyecciones.marcarAulaCerrada(AULA, AHORA);

    assertThatThrownBy(() -> servicio.crear(comando(true), null, docente()))
        .isInstanceOfSatisfying(
            ConflictException.class,
            error -> {
              assertThat(error.code()).isEqualTo("ASG-AULA-CERRADA");
              assertThat(error.getMessage()).contains("cerrada");
            });
    assertThatThrownBy(
            () ->
                servicio.actualizar(
                    borrador.id(),
                    new ActualizarTareaCommand("Nuevo", null, null, null, null, null),
                    0,
                    docente()))
        .isInstanceOfSatisfying(
            ConflictException.class,
            error -> assertThat(error.code()).isEqualTo("ASG-AULA-CERRADA"));
    assertThatThrownBy(() -> servicio.publicar(borrador.id(), 0, null, docente()))
        .isInstanceOfSatisfying(
            ConflictException.class,
            error -> assertThat(error.code()).isEqualTo("ASG-AULA-CERRADA"));

    assertThat(tareas.guardadas).hasSize(2);
    assertThat(outbox.eventos).hasSize(eventosAntes);
    assertThat(servicio.obtener(borrador.id(), docente())).isEqualTo(borrador);
    assertThat(servicio.obtener(publicada.id(), docente())).isEqualTo(publicada);
    assertThat(servicio.listar(AULA, null, null, docente())).hasSize(2);
  }

  @Test
  void staleIfMatchAndAConcurrentWriterAnswerPreconditionFailed() {
    Tarea borrador = servicio.crear(comando(true), null, docente()).tarea();

    assertThatThrownBy(
            () ->
                servicio.actualizar(
                    borrador.id(),
                    new ActualizarTareaCommand("Nuevo", null, null, null, null, null),
                    5,
                    docente()))
        .isInstanceOfSatisfying(
            VersionDesactualizadaException.class,
            error -> {
              assertThat(error.code()).isEqualTo("ASG-VERSION-DESACTUALIZADA");
              assertThat(error.getMessage()).contains("5").contains("0");
            });
    assertThatThrownBy(() -> servicio.publicar(borrador.id(), 3, null, docente()))
        .isInstanceOf(VersionDesactualizadaException.class);

    tareas.fallarSiguienteActualizacion = true;
    assertThatThrownBy(
            () ->
                servicio.actualizar(
                    borrador.id(),
                    new ActualizarTareaCommand("Nuevo", null, null, null, null, null),
                    0,
                    docente()))
        .isInstanceOf(VersionDesactualizadaException.class);
    assertThat(tareas.guardadas.get(borrador.id()).titulo()).isEqualTo("Ensayo 1");

    tareas.fallarSiguienteActualizacion = true;
    assertThatThrownBy(() -> servicio.publicar(borrador.id(), 0, "pk-1", docente()))
        .isInstanceOf(VersionDesactualizadaException.class);
    assertThat(outbox.eventos).isEmpty();
  }

  @Test
  void idempotencyKeysReplayCreationAndPublicationPerActor() {
    ResultadoTarea primera = servicio.crear(comando(false), "misma-clave", docente());
    ResultadoTarea repetida =
        servicio.crear(
            new CrearTareaCommand(
                AULA, UNIDAD, "Otro título", null, new BigDecimal("5"), VENCE, true, true, null),
            "misma-clave",
            docente());

    assertThat(primera.creado()).isTrue();
    assertThat(repetida.creado()).isFalse();
    assertThat(repetida.tarea()).isEqualTo(primera.tarea());
    assertThat(tareas.guardadas).hasSize(1);
    assertThat(outbox.eventos).hasSize(1);

    proyecciones.aulaConTitular(OTRA_AULA, OTRO_DOCENTE);
    ResultadoTarea otroDocente =
        servicio.crear(comandoEnAula(OTRA_AULA), "misma-clave", actor(OTRO_DOCENTE, Rol.DOCENTE));
    assertThat(otroDocente.creado()).isTrue();
    assertThat(otroDocente.tarea().id()).isNotEqualTo(primera.tarea().id());
    assertThat(tareas.guardadas).hasSize(2);

    Tarea borrador = servicio.crear(comando(true), null, docente()).tarea();
    assertThatThrownBy(() -> servicio.crear(comando(false), "   ", docente()))
        .isInstanceOfSatisfying(
            ValidationException.class,
            error -> assertThat(error.code()).isEqualTo("ASG-IDEMPOTENCIA"));
    assertThatThrownBy(() -> servicio.crear(comando(false), "x".repeat(101), docente()))
        .isInstanceOf(ValidationException.class);
    assertThatThrownBy(() -> servicio.publicar(borrador.id(), 0, "  ", docente()))
        .isInstanceOf(ValidationException.class);

    ResultadoTarea publicada = servicio.publicar(borrador.id(), 0, "pub-1", docente());
    ResultadoTarea replay = servicio.publicar(borrador.id(), 0, "pub-1", docente());
    assertThat(publicada.creado()).isTrue();
    assertThat(replay.creado()).isFalse();
    assertThat(replay.tarea()).isEqualTo(publicada.tarea());
    assertThat(outbox.eventos).hasSize(2);
  }

  @Test
  void aUnitMustBePublishedAndBelongToTheRequestedClassroomWhenProvided() {
    CrearTareaCommand unidadDesconocida =
        new CrearTareaCommand(
            AULA, OTRA_UNIDAD, "T", null, BigDecimal.TEN, VENCE, false, true, null);
    assertThatThrownBy(() -> servicio.crear(unidadDesconocida, "u1", docente()))
        .isInstanceOfSatisfying(
            ValidationException.class,
            error -> assertThat(error.code()).isEqualTo("ASG-UNIDAD-NO-DISPONIBLE"));

    proyecciones.unidadEnAula(OTRA_UNIDAD, OTRA_AULA, ANTES);
    assertThatThrownBy(() -> servicio.crear(unidadDesconocida, "u2", docente()))
        .isInstanceOfSatisfying(
            ValidationException.class,
            error -> assertThat(error.code()).isEqualTo("ASG-UNIDAD-AULA"));

    CrearTareaCommand sinUnidad =
        new CrearTareaCommand(AULA, null, "T", null, BigDecimal.TEN, VENCE, false, true, null);
    Tarea tarea = servicio.crear(sinUnidad, "u3", docente()).tarea();
    assertThat(tarea.unidadId()).isNull();

    CrearTareaCommand conUnidad =
        new CrearTareaCommand(AULA, UNIDAD, "T2", null, BigDecimal.TEN, VENCE, false, true, null);
    assertThat(servicio.crear(conUnidad, "u4", docente()).tarea().unidadId()).isEqualTo(UNIDAD);
  }

  @Test
  void listingAppliesUnitStateAndVisibilityRules() {
    Tarea publicadaUnidad = servicio.crear(comando(false), "l1", docente()).tarea();
    CrearTareaCommand borradorSinUnidad =
        new CrearTareaCommand(
            AULA, null, "Borrador", null, BigDecimal.TEN, VENCE, false, true, null);
    Tarea borrador = servicio.crear(borradorSinUnidad, "l2", docente()).tarea();

    assertThat(servicio.listar(AULA, UNIDAD, null, docente()))
        .extracting(Tarea::id)
        .containsExactly(publicadaUnidad.id());
    assertThat(servicio.listar(AULA, null, EstadoTarea.BORRADOR, docente()))
        .extracting(Tarea::id)
        .containsExactly(borrador.id());
    assertThat(servicio.listar(AULA, null, EstadoTarea.PUBLICADA, docente()))
        .extracting(Tarea::id)
        .containsExactly(publicadaUnidad.id());
    assertThat(servicio.listar(AULA, UNIDAD, EstadoTarea.BORRADOR, docente())).isEmpty();

    Actor estudiante = actor(ESTUDIANTE, Rol.ESTUDIANTE);
    assertThat(servicio.listar(AULA, null, null, estudiante))
        .extracting(Tarea::id)
        .containsExactly(publicadaUnidad.id());
    assertThat(servicio.listar(AULA, null, EstadoTarea.BORRADOR, estudiante)).isEmpty();
    assertThat(servicio.listar(OTRA_AULA, null, null, docente())).isEmpty();
  }

  @Test
  void readingAnUnknownAssignmentAnswersNotFound() {
    assertThatThrownBy(() -> servicio.obtener(id(999), docente()))
        .isInstanceOfSatisfying(
            NotFoundException.class,
            error -> assertThat(error.code()).isEqualTo("ASG-TAREA-NO-ENCONTRADA"));
    assertThatThrownBy(
            () ->
                servicio.actualizar(
                    id(999),
                    new ActualizarTareaCommand("T", null, null, null, null, null),
                    0,
                    docente()))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> servicio.publicar(id(999), 0, null, docente()))
        .isInstanceOf(NotFoundException.class);
  }
}

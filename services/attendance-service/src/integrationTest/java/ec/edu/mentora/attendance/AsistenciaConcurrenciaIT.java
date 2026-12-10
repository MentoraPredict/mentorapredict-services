package ec.edu.mentora.attendance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.attendance.application.AsistenciaService;
import ec.edu.mentora.attendance.application.RecursoNoEncontradoException;
import ec.edu.mentora.attendance.application.port.out.ActorProvider;
import ec.edu.mentora.attendance.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.attendance.application.port.out.ActorProvider.Role;
import ec.edu.mentora.attendance.application.port.out.ProyeccionRelaciones;
import ec.edu.mentora.attendance.application.port.out.RelacionAcademicaPort;
import ec.edu.mentora.attendance.domain.EstadoAsistencia;
import ec.edu.mentora.attendance.domain.RegistroAsistencia;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = "spring.datasource.hikari.maximum-pool-size=8")
@ContextConfiguration(initializers = PostgresPorRoles.class)
@Import(AsistenciaConcurrenciaIT.StubActorConfiguration.class)
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
class AsistenciaConcurrenciaIT {

  private static final UUID TENANT = UUID.fromString("00000000-0000-4000-8000-000000000101");
  private static final UUID OTHER_TENANT = UUID.fromString("00000000-0000-4000-8000-000000000102");
  private static final UUID TEACHER = UUID.fromString("00000000-0000-4000-8000-000000000103");
  private static final UUID OTHER_TEACHER = UUID.fromString("00000000-0000-4000-8000-000000000104");
  private static final LocalDate DATE = LocalDate.parse("2026-11-30");

  @Autowired private AsistenciaService service;
  @Autowired private RelacionAcademicaPort relaciones;
  @Autowired private ProyeccionRelaciones proyeccion;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private PlatformTransactionManager transactionManager;

  private Actor teacher;

  @BeforeEach
  void setUp() {
    teacher = new Actor(TEACHER, TENANT, Set.of(Role.TEACHER));
    StubActorConfiguration.ACTOR.set(teacher);
  }

  @AfterEach
  void tearDown() {
    StubActorConfiguration.ACTOR.remove();
  }

  @Test
  @SuppressWarnings("checkstyle:MethodLength")
  void concurrentDuplicateRegistrationsKeepOneRecordAndOneEvent() throws Exception {
    UUID classroomId = UUID.randomUUID();
    UUID studentId = UUID.randomUUID();
    givenClassroom(classroomId, studentId);
    var session = service.abrirSesion(TENANT, classroomId, DATE);

    assertThat(service.listar(TENANT, session.id())).isEmpty();

    CountDownLatch ready = new CountDownLatch(2);
    CountDownLatch start = new CountDownLatch(1);
    RegistroAsistencia first;
    RegistroAsistencia second;
    try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
      Future<RegistroAsistencia> firstCall =
          executor.submit(
              () ->
                  registrarUnaVez(
                      new ConcurrentAttempt(TENANT, session.id(), studentId, ready, start)));
      Future<RegistroAsistencia> secondCall =
          executor.submit(
              () ->
                  registrarUnaVez(
                      new ConcurrentAttempt(TENANT, session.id(), studentId, ready, start)));

      ready.await();
      start.countDown();
      first = firstCall.get();
      second = secondCall.get();
    }

    // A replay with the same state is idempotent: both callers receive the same record.
    assertThat(second.id()).isEqualTo(first.id());

    service.cerrarSesion(TENANT, session.id());
    service.cerrarSesion(TENANT, session.id());

    Long attendanceCount =
        queryInTenant(
            TENANT, "select count(*) from registro_asistencia where sesion_id = ?", session.id());
    Long recordEvents =
        queryInTenant(
            TENANT,
            "select count(*) from outbox"
                + " where aggregate_id = ? and event_type = 'AsistenciaRegistrada'",
            session.id());
    Long closeEvents =
        queryInTenant(
            TENANT,
            "select count(*) from outbox where aggregate_id = ? and event_type = 'SesionCerrada'",
            session.id());
    assertThat(attendanceCount).isEqualTo(1L);
    assertThat(recordEvents).isEqualTo(1L);
    assertThat(closeEvents).isEqualTo(1L);
  }

  @Test
  void studentOnlySeesTheirOwnRecordsAndOnlyTheirOwnClassroom() {
    UUID classroomId = UUID.randomUUID();
    UUID ownStudent = UUID.randomUUID();
    UUID otherStudent = UUID.randomUUID();
    givenClassroom(classroomId, ownStudent);
    givenEnrollment(classroomId, otherStudent);
    var session = service.abrirSesion(TENANT, classroomId, DATE);
    service.registrar(TENANT, session.id(), ownStudent, EstadoAsistencia.PRESENTE);
    service.registrar(TENANT, session.id(), otherStudent, EstadoAsistencia.ATRASO);

    StubActorConfiguration.ACTOR.set(new Actor(ownStudent, TENANT, Set.of(Role.STUDENT)));

    List<?> visible = service.listar(TENANT, session.id());
    assertThat(visible).hasSize(1);
    assertThat(service.obtenerSesion(TENANT, session.id())).isNotNull();

    StubActorConfiguration.ACTOR.set(new Actor(UUID.randomUUID(), TENANT, Set.of(Role.STUDENT)));
    assertThatThrownBy(() -> service.obtenerSesion(TENANT, session.id()))
        .isInstanceOf(SecurityException.class);
  }

  @Test
  void aTeacherCannotManageAClassroomTheyAreNotAssignedTo() {
    UUID classroomId = UUID.randomUUID();
    UUID studentId = UUID.randomUUID();
    givenClassroom(classroomId, studentId);

    StubActorConfiguration.ACTOR.set(new Actor(OTHER_TEACHER, TENANT, Set.of(Role.TEACHER)));

    assertThatThrownBy(() -> service.abrirSesion(TENANT, classroomId, DATE))
        .isInstanceOf(SecurityException.class);
  }

  @Test
  void aDeclaredTenantThatDiffersFromTheTokenIsRejected() {
    UUID classroomId = UUID.randomUUID();
    UUID studentId = UUID.randomUUID();
    givenClassroom(classroomId, studentId);
    var session = service.abrirSesion(TENANT, classroomId, DATE);

    assertThatThrownBy(() -> service.obtenerSesion(OTHER_TENANT, session.id()))
        .isInstanceOf(SecurityException.class);
  }

  @Test
  void aSessionOfAnotherInstitutionIsNotVisible() {
    UUID classroomId = UUID.randomUUID();
    UUID studentId = UUID.randomUUID();
    givenClassroom(classroomId, studentId);
    var session = service.abrirSesion(TENANT, classroomId, DATE);

    StubActorConfiguration.ACTOR.set(new Actor(OTHER_TEACHER, OTHER_TENANT, Set.of(Role.TEACHER)));

    assertThatThrownBy(() -> service.obtenerSesion(OTHER_TENANT, session.id()))
        .isInstanceOf(RecursoNoEncontradoException.class);
  }

  @Test
  void everyAttendanceTableForcesTenantIsolation() {
    assertThat(rlsIsForced("sesion_asistencia")).isTrue();
    assertThat(rlsIsForced("registro_asistencia")).isTrue();
    assertThat(rlsIsForced("attendance_justification")).isTrue();
    assertThat(rlsIsForced("justification_audit")).isTrue();
    assertThat(rlsIsForced("aula_docente")).isTrue();
    assertThat(rlsIsForced("aula_estudiante")).isTrue();
    assertThat(rlsIsForced("representante_estudiante")).isTrue();
  }

  @Test
  @SuppressWarnings("checkstyle:MethodLength")
  void projectionsApplyAddRemoveAndIgnoreDuplicatedOrOutOfOrderEvents() {
    UUID classroomId = UUID.randomUUID();
    UUID teacherId = UUID.randomUUID();
    UUID studentId = UUID.randomUUID();
    UUID representativeId = UUID.randomUUID();
    UUID linkId = UUID.randomUUID();
    Instant first = Instant.parse("2026-11-30T08:00:00Z");
    Instant removal = first.plusSeconds(3_600);

    inTenantTransaction(
        TENANT,
        () -> {
          proyeccion.docenteDeAula(classroomId, teacherId, first);
          proyeccion.matricular(classroomId, studentId, first);
          proyeccion.vincular(linkId, representativeId, studentId, first);
          return null;
        });

    assertThat(
            inTenantTransaction(TENANT, () -> relaciones.docenteAsignado(classroomId, teacherId)))
        .isTrue();
    assertThat(
            inTenantTransaction(
                TENANT, () -> relaciones.estudianteMatriculado(classroomId, studentId)))
        .isTrue();
    assertThat(
            inTenantTransaction(
                TENANT, () -> relaciones.representanteVinculado(representativeId, studentId)))
        .isTrue();
    assertThat(
            inTenantTransaction(
                TENANT,
                () -> relaciones.representanteTieneEstudianteEnAula(representativeId, classroomId)))
        .isTrue();

    inTenantTransaction(
        TENANT,
        () -> {
          proyeccion.retirar(classroomId, studentId, removal);
          proyeccion.revocarVinculo(linkId, representativeId, studentId, removal);
          return null;
        });
    assertThat(
            inTenantTransaction(
                TENANT, () -> relaciones.estudianteMatriculado(classroomId, studentId)))
        .isFalse();
    assertThat(
            inTenantTransaction(
                TENANT, () -> relaciones.representanteVinculado(representativeId, studentId)))
        .isFalse();

    inTenantTransaction(
        TENANT,
        () -> {
          proyeccion.matricular(classroomId, studentId, first);
          proyeccion.vincular(linkId, representativeId, studentId, first);
          return null;
        });
    assertThat(
            inTenantTransaction(
                TENANT, () -> relaciones.estudianteMatriculado(classroomId, studentId)))
        .isFalse();
    assertThat(
            inTenantTransaction(
                TENANT, () -> relaciones.representanteVinculado(representativeId, studentId)))
        .isFalse();

    Instant reinstated = removal.plusSeconds(60);
    inTenantTransaction(
        TENANT,
        () -> {
          proyeccion.matricular(classroomId, studentId, reinstated);
          proyeccion.vincular(linkId, representativeId, studentId, reinstated);
          return null;
        });
    assertThat(
            inTenantTransaction(
                TENANT, () -> relaciones.estudianteMatriculado(classroomId, studentId)))
        .isTrue();
    assertThat(
            inTenantTransaction(
                TENANT, () -> relaciones.representanteVinculado(representativeId, studentId)))
        .isTrue();
  }

  private void givenClassroom(UUID classroomId, UUID studentId) {
    inTenant(
        TENANT,
        () -> {
          jdbc.update(
              "insert into aula_docente (tenant_id, aula_id, docente_id) values (?, ?, ?)",
              TENANT,
              classroomId,
              TEACHER);
          jdbc.update(
              "insert into aula_estudiante (tenant_id, aula_id, estudiante_id) values (?, ?, ?)",
              TENANT,
              classroomId,
              studentId);
        });
  }

  private void givenEnrollment(UUID classroomId, UUID studentId) {
    inTenant(
        TENANT,
        () ->
            jdbc.update(
                "insert into aula_estudiante (tenant_id, aula_id, estudiante_id) values (?, ?, ?)",
                TENANT,
                classroomId,
                studentId));
  }

  private boolean rlsIsForced(String tableName) {
    return Objects.requireNonNull(
        jdbc.queryForObject(
            "select relrowsecurity and relforcerowsecurity from pg_class where relname = ?",
            Boolean.class,
            tableName),
        "Expected the migrated table to exist");
  }

  private RegistroAsistencia registrarUnaVez(ConcurrentAttempt attempt) {
    StubActorConfiguration.ACTOR.set(teacher);
    attempt.ready().countDown();
    try {
      attempt.start().await();
      return service.registrar(
          attempt.tenantId(), attempt.sessionId(), attempt.studentId(), EstadoAsistencia.PRESENTE);
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Concurrent attendance test was interrupted", exception);
    } finally {
      StubActorConfiguration.ACTOR.remove();
    }
  }

  private record ConcurrentAttempt(
      UUID tenantId, UUID sessionId, UUID studentId, CountDownLatch ready, CountDownLatch start) {}

  private void inTenant(UUID tenantId, Runnable work) {
    TransactionTemplate transaction = new TransactionTemplate(transactionManager);
    transaction.executeWithoutResult(
        status -> {
          jdbc.queryForObject(
              "select set_config('app.tenant_id', ?, true)", String.class, tenantId.toString());
          work.run();
        });
  }

  private <T> T inTenantTransaction(UUID tenantId, Supplier<T> work) {
    TenantContext.set(tenantId);
    try {
      TransactionTemplate transaction = new TransactionTemplate(transactionManager);
      return transaction.execute(
          status -> {
            jdbc.queryForObject(
                "select set_config('app.tenant_id', ?, true)", String.class, tenantId.toString());
            return work.get();
          });
    } finally {
      TenantContext.clear();
    }
  }

  private Long queryInTenant(UUID tenantId, String query, UUID sessionId) {
    TransactionTemplate transaction = new TransactionTemplate(transactionManager);
    return transaction.execute(
        status -> {
          jdbc.queryForObject(
              "select set_config('app.tenant_id', ?, true)", String.class, tenantId.toString());
          return Objects.requireNonNull(
              jdbc.queryForObject(query, Long.class, sessionId), "Expected a count result");
        });
  }

  @TestConfiguration
  static class StubActorConfiguration {
    private static final ThreadLocal<Actor> ACTOR = new ThreadLocal<>();

    @Bean
    @Primary
    ActorProvider actorProvider() {
      return () -> {
        Actor actor = ACTOR.get();
        if (actor == null) {
          throw new SecurityException("No test actor was configured");
        }
        return actor;
      };
    }
  }
}

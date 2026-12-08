package ec.edu.mentora.attendance;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.attendance.application.AsistenciaService;
import ec.edu.mentora.attendance.application.ConflictoAsistenciaException;
import ec.edu.mentora.attendance.domain.EstadoAsistencia;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = "spring.datasource.hikari.maximum-pool-size=8")
@ContextConfiguration(initializers = PostgresPorRoles.class)
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
class AsistenciaConcurrenciaIT {

  @Autowired private AsistenciaService service;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private PlatformTransactionManager transactionManager;

  @Test
  void onlyOneConcurrentAttendanceRecordCanBeCreatedAndCloseEventIsUnique() throws Exception {
    UUID tenantId = UUID.randomUUID();
    UUID classroomId = UUID.randomUUID();
    UUID studentId = UUID.randomUUID();
    var session = service.abrirSesion(tenantId, classroomId, LocalDate.parse("2026-11-30"));

    assertThat(service.listar(tenantId, session.id())).isEmpty();

    CountDownLatch ready = new CountDownLatch(2);
    CountDownLatch start = new CountDownLatch(1);
    try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
      Future<Boolean> first =
          executor.submit(
              () ->
                  registrarUnaVez(
                      new ConcurrentAttempt(tenantId, session.id(), studentId, ready, start)));
      Future<Boolean> second =
          executor.submit(
              () ->
                  registrarUnaVez(
                      new ConcurrentAttempt(tenantId, session.id(), studentId, ready, start)));

      ready.await();
      start.countDown();
      int created = (first.get() ? 1 : 0) + (second.get() ? 1 : 0);
      assertThat(created).isEqualTo(1);
    }

    service.cerrarSesion(tenantId, session.id());
    service.cerrarSesion(tenantId, session.id());

    Long attendanceCount =
        enTenant(
            tenantId, "select count(*) from registro_asistencia where sesion_id = ?", session.id());
    Long closeEvents =
        enTenant(
            tenantId,
            "select count(*) from outbox where aggregate_id = ? and event_type = 'SesionCerrada'",
            session.id());
    assertThat(attendanceCount).isEqualTo(1L);
    assertThat(closeEvents).isEqualTo(1L);
  }

  @Test
  void justificationAndAuditTablesEnforceTenantIsolation() {
    assertThat(rlsIsForced("attendance_justification")).isTrue();
    assertThat(rlsIsForced("justification_audit")).isTrue();
  }

  private boolean rlsIsForced(String tableName) {
    return Objects.requireNonNull(
        jdbc.queryForObject(
            "select relrowsecurity and relforcerowsecurity from pg_class where relname = ?",
            Boolean.class,
            tableName),
        "Expected the migrated table to exist");
  }

  private boolean registrarUnaVez(ConcurrentAttempt attempt) {
    attempt.ready().countDown();
    try {
      attempt.start().await();
      service.registrar(
          attempt.tenantId(), attempt.sessionId(), attempt.studentId(), EstadoAsistencia.PRESENTE);
      return true;
    } catch (ConflictoAsistenciaException exception) {
      return false;
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Concurrent attendance test was interrupted", exception);
    }
  }

  private record ConcurrentAttempt(
      UUID tenantId, UUID sessionId, UUID studentId, CountDownLatch ready, CountDownLatch start) {}

  private Long enTenant(UUID tenantId, String query, UUID sessionId) {
    TransactionTemplate transaction = new TransactionTemplate(transactionManager);
    return transaction.execute(
        status -> {
          jdbc.queryForObject(
              "select set_config('app.tenant_id', ?, true)", String.class, tenantId.toString());
          return Objects.requireNonNull(
              jdbc.queryForObject(query, Long.class, sessionId), "Expected a count result");
        });
  }
}

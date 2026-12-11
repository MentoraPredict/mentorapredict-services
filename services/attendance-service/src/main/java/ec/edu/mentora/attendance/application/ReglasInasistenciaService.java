package ec.edu.mentora.attendance.application;

import ec.edu.mentora.attendance.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.attendance.application.port.out.AuditPort;
import ec.edu.mentora.attendance.application.port.out.AuditPort.AuditEntry;
import ec.edu.mentora.attendance.application.port.out.ReglasInasistenciaPort;
import ec.edu.mentora.attendance.domain.ReglaInasistencia;
import ec.edu.mentora.platform.tenant.TenantScope;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads and replaces the absence rules of the institution. */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@Service
public class ReglasInasistenciaService {

  private final ReglasInasistenciaPort repositorio;
  private final AuditPort auditoria;
  private final ContextoAsistencia contexto;

  public ReglasInasistenciaService(
      ReglasInasistenciaPort repositorio, AuditPort auditoria, ContextoAsistencia contexto) {
    this.repositorio = repositorio;
    this.auditoria = auditoria;
    this.contexto = contexto;
  }

  @Transactional
  public ReglaInasistencia obtener(@Nullable UUID tenantDeclarado) {
    Actor actor = contexto.actor(tenantDeclarado);
    return TenantScope.enTenant(
        actor.tenantId(),
        () -> {
          contexto.autorizacion().exigirLecturaDeReglas(actor);
          return repositorio
              .buscar()
              .orElseGet(() -> ReglaInasistencia.porDefecto(actor.tenantId(), contexto.now()));
        });
  }

  @Transactional
  public ReglaInasistencia actualizar(
      @Nullable UUID tenantDeclarado, ActualizarReglasCommand comando) {
    Actor actor = contexto.actor(tenantDeclarado);
    return TenantScope.enTenant(
        actor.tenantId(),
        () -> {
          contexto.autorizacion().exigirActualizacionDeReglas(actor);
          ReglaInasistencia regla =
              new ReglaInasistencia(
                  actor.tenantId(),
                  comando.diasCorreccion(),
                  comando.diasFaltaConsecutiva(),
                  comando.umbralPreaviso(),
                  comando.umbralCritico(),
                  comando.versionEsperada(),
                  contexto.now(),
                  actor.actorId());
          ReglaInasistencia guardada = repositorio.guardar(regla, comando.versionEsperada());
          auditoria.record(
              new AuditEntry(
                  actor.tenantId(),
                  actor.actorId(),
                  null,
                  "ATTENDANCE_RULES_UPDATED",
                  contexto.now(),
                  Map.of("version", guardada.version())));
          return guardada;
        });
  }
}

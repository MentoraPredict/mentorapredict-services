package ec.edu.mentora.attendance.application;

import ec.edu.mentora.attendance.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.attendance.application.port.out.AsistenciaRepositoryPort;
import ec.edu.mentora.attendance.application.port.out.AuditPort.AuditEntry;
import ec.edu.mentora.attendance.application.port.out.EventosAsistenciaPort;
import ec.edu.mentora.attendance.application.port.out.OutboxEvent;
import ec.edu.mentora.attendance.domain.EstadoAsistencia;
import ec.edu.mentora.attendance.domain.RegistroAsistencia;
import ec.edu.mentora.attendance.domain.SesionAsistencia;
import ec.edu.mentora.platform.tenant.TenantScope;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@Service
public class AsistenciaService {

  private final AsistenciaRepositoryPort repositorio;
  private final EventosAsistenciaPort eventos;
  private final ContextoAsistencia contexto;

  public AsistenciaService(
      AsistenciaRepositoryPort repositorio,
      EventosAsistenciaPort eventos,
      ContextoAsistencia contexto) {
    this.repositorio = repositorio;
    this.eventos = eventos;
    this.contexto = contexto;
  }

  @Transactional
  public SesionAsistencia abrirSesion(
      @Nullable UUID tenantDeclarado, UUID aulaId, LocalDate fecha) {
    Actor actor = contexto.actor(tenantDeclarado);
    return TenantScope.enTenant(actor.tenantId(), () -> crearSesion(actor, aulaId, fecha));
  }

  private SesionAsistencia crearSesion(Actor actor, UUID aulaId, LocalDate fecha) {
    contexto.autorizacion().exigirDocenteDeAula(actor, aulaId);
    Instant ahora = contexto.now();
    SesionAsistencia sesion =
        new SesionAsistencia(
            contexto.newId(),
            actor.tenantId(),
            aulaId,
            fecha,
            SesionAsistencia.EstadoSesion.ABIERTA,
            ahora,
            null);
    SesionAsistencia creada = repositorio.abrirSesion(sesion);
    eventos.publish(
        new OutboxEvent(
            actor.tenantId(),
            contexto.newId(),
            "SesionAsistencia",
            creada.id(),
            "SesionAbierta",
            ahora,
            Map.of(
                "sesionId",
                creada.id(),
                "aulaId",
                creada.aulaId(),
                "fecha",
                creada.fecha(),
                "abiertaEn",
                ahora.toEpochMilli())));
    eventos.audit(
        entrada(
            actor,
            "ATTENDANCE_SESSION_OPENED",
            Map.of("sesionId", creada.id(), "aulaId", creada.aulaId())));
    return creada;
  }

  @Transactional
  public SesionAsistencia obtenerSesion(@Nullable UUID tenantDeclarado, UUID sesionId) {
    Actor actor = contexto.actor(tenantDeclarado);
    return TenantScope.enTenant(actor.tenantId(), () -> leerSesion(actor, sesionId));
  }

  private SesionAsistencia leerSesion(Actor actor, UUID sesionId) {
    SesionAsistencia sesion = repositorio.obtenerSesion(sesionId);
    contexto.autorizacion().exigirLecturaDeAula(actor, sesion.aulaId());
    eventos.audit(
        entrada(
            actor,
            "ATTENDANCE_SESSION_READ",
            Map.of("sesionId", sesion.id(), "aulaId", sesion.aulaId())));
    return sesion;
  }

  @Transactional
  public RegistroAsistencia registrar(
      @Nullable UUID tenantDeclarado, UUID sesionId, UUID estudianteId, EstadoAsistencia estado) {
    Actor actor = contexto.actor(tenantDeclarado);
    return TenantScope.enTenant(
        actor.tenantId(), () -> registrarEnSesion(actor, sesionId, estudianteId, estado));
  }

  private RegistroAsistencia registrarEnSesion(
      Actor actor, UUID sesionId, UUID estudianteId, EstadoAsistencia estado) {
    SesionAsistencia sesion = repositorio.obtenerSesion(sesionId);
    contexto.autorizacion().exigirRegistroDeAsistencia(actor, sesion.aulaId(), estudianteId);
    repositorio.bloquearSesionAbierta(sesionId);
    Instant ahora = contexto.now();
    RegistroAsistencia registro =
        new RegistroAsistencia(
            contexto.newId(), actor.tenantId(), sesionId, estudianteId, estado, ahora);
    RegistroAsistencia creado = repositorio.registrar(registro);
    eventos.publish(
        new OutboxEvent(
            actor.tenantId(),
            contexto.newId(),
            "SesionAsistencia",
            sesionId,
            "AsistenciaRegistrada",
            ahora,
            Map.of(
                "sesionId",
                sesionId,
                "registroId",
                creado.id(),
                "estudianteId",
                estudianteId,
                "estado",
                estado.name(),
                "registradaEn",
                ahora.toEpochMilli())));
    eventos.audit(
        entrada(
            actor, "ATTENDANCE_RECORDED", Map.of("sesionId", sesionId, "registroId", creado.id())));
    return creado;
  }

  @Transactional
  public SesionAsistencia cerrarSesion(@Nullable UUID tenantDeclarado, UUID sesionId) {
    Actor actor = contexto.actor(tenantDeclarado);
    return TenantScope.enTenant(actor.tenantId(), () -> cerrar(actor, sesionId));
  }

  private SesionAsistencia cerrar(Actor actor, UUID sesionId) {
    SesionAsistencia sesion = repositorio.obtenerSesion(sesionId);
    contexto.autorizacion().exigirDocenteDeAula(actor, sesion.aulaId());
    Instant ahora = contexto.now();
    boolean cerradaAhora = repositorio.cerrarSesion(sesionId, ahora);
    if (cerradaAhora) {
      eventos.publish(
          new OutboxEvent(
              actor.tenantId(),
              contexto.newId(),
              "SesionAsistencia",
              sesionId,
              "SesionCerrada",
              ahora,
              Map.of("sesionId", sesionId, "cerradaEn", ahora.toEpochMilli())));
      eventos.audit(entrada(actor, "ATTENDANCE_SESSION_CLOSED", Map.of("sesionId", sesionId)));
    }
    return repositorio.obtenerSesion(sesionId);
  }

  @Transactional
  public List<RegistroAsistencia> listar(@Nullable UUID tenantDeclarado, UUID sesionId) {
    Actor actor = contexto.actor(tenantDeclarado);
    return TenantScope.enTenant(actor.tenantId(), () -> listarVisibles(actor, sesionId));
  }

  private List<RegistroAsistencia> listarVisibles(Actor actor, UUID sesionId) {
    SesionAsistencia sesion = repositorio.obtenerSesion(sesionId);
    contexto.autorizacion().exigirLecturaDeAula(actor, sesion.aulaId());
    List<RegistroAsistencia> visibles =
        contexto.autorizacion().visibles(actor, repositorio.listarPorSesion(sesionId));
    eventos.audit(
        entrada(
            actor,
            "ATTENDANCE_LIST_READ",
            Map.of("sesionId", sesionId, "visibleRecords", visibles.size())));
    return visibles;
  }

  private AuditEntry entrada(Actor actor, String action, Map<String, Object> details) {
    return new AuditEntry(actor.tenantId(), actor.actorId(), null, action, contexto.now(), details);
  }
}

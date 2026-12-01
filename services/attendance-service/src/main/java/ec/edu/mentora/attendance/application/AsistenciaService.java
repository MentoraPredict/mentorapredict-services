package ec.edu.mentora.attendance.application;

import ec.edu.mentora.attendance.application.port.out.AsistenciaRepositoryPort;
import ec.edu.mentora.attendance.application.port.out.EventoOutboxPort;
import ec.edu.mentora.attendance.domain.EstadoAsistencia;
import ec.edu.mentora.attendance.domain.RegistroAsistencia;
import ec.edu.mentora.attendance.domain.SesionAsistencia;
import ec.edu.mentora.attendance.domain.UuidV7;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AsistenciaService {

  private final AsistenciaRepositoryPort repositorio;
  private final EventoOutboxPort outbox;
  private final Clock reloj;

  public AsistenciaService(
      AsistenciaRepositoryPort repositorio, EventoOutboxPort outbox, Clock reloj) {
    this.repositorio = repositorio;
    this.outbox = outbox;
    this.reloj = reloj;
  }

  @Transactional
  public SesionAsistencia abrirSesion(UUID tenantId, UUID aulaId, LocalDate fecha) {
    repositorio.establecerTenant(tenantId);
    Instant ahora = reloj.instant();
    SesionAsistencia sesion =
        new SesionAsistencia(
            UuidV7.generar(ahora.toEpochMilli()),
            tenantId,
            aulaId,
            fecha,
            SesionAsistencia.EstadoSesion.ABIERTA,
            ahora,
            null);
    SesionAsistencia creada = repositorio.abrirSesion(sesion);
    outbox.guardar(
        tenantId,
        UuidV7.generar(ahora.toEpochMilli()),
        "SesionAsistencia",
        creada.id(),
        "SesionAbierta",
        ahora,
        Map.of("sesionId", creada.id(), "aulaId", creada.aulaId(), "fecha", creada.fecha()));
    return creada;
  }

  @Transactional(readOnly = true)
  public SesionAsistencia obtenerSesion(UUID tenantId, UUID sesionId) {
    repositorio.establecerTenant(tenantId);
    return repositorio.obtenerSesion(sesionId);
  }

  @Transactional
  public RegistroAsistencia registrar(
      UUID tenantId, UUID sesionId, UUID estudianteId, EstadoAsistencia estado) {
    repositorio.establecerTenant(tenantId);
    repositorio.bloquearSesionAbierta(sesionId);
    Instant ahora = reloj.instant();
    RegistroAsistencia registro =
        new RegistroAsistencia(
            UuidV7.generar(ahora.toEpochMilli()),
            tenantId,
            sesionId,
            estudianteId,
            estado,
            ahora);
    RegistroAsistencia creado = repositorio.registrar(registro);
    outbox.guardar(
        tenantId,
        UuidV7.generar(ahora.toEpochMilli()),
        "SesionAsistencia",
        sesionId,
        "AsistenciaRegistrada",
        ahora,
        Map.of(
            "sesionId", sesionId,
            "registroId", creado.id(),
            "estudianteId", estudianteId,
            "estado", estado.name()));
    return creado;
  }

  @Transactional
  public SesionAsistencia cerrarSesion(UUID tenantId, UUID sesionId) {
    repositorio.establecerTenant(tenantId);
    Instant ahora = reloj.instant();
    boolean cerradaAhora = repositorio.cerrarSesion(sesionId, ahora);
    SesionAsistencia sesion = repositorio.obtenerSesion(sesionId);
    if (cerradaAhora) {
      outbox.guardar(
          tenantId,
          UuidV7.generar(ahora.toEpochMilli()),
          "SesionAsistencia",
          sesionId,
          "SesionCerrada",
          ahora,
          Map.of("sesionId", sesionId, "cerradaEn", ahora));
    }
    return sesion;
  }

  @Transactional(readOnly = true)
  public List<RegistroAsistencia> listar(UUID tenantId, UUID sesionId) {
    repositorio.establecerTenant(tenantId);
    repositorio.obtenerSesion(sesionId);
    return repositorio.listarPorSesion(sesionId);
  }
}

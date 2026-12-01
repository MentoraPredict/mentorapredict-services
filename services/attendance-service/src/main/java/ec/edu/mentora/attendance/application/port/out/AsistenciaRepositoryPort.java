package ec.edu.mentora.attendance.application.port.out;

import ec.edu.mentora.attendance.domain.RegistroAsistencia;
import ec.edu.mentora.attendance.domain.SesionAsistencia;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface AsistenciaRepositoryPort {

  void establecerTenant(UUID tenantId);

  SesionAsistencia abrirSesion(SesionAsistencia sesion);

  SesionAsistencia obtenerSesion(UUID sesionId);

  void bloquearSesionAbierta(UUID sesionId);

  RegistroAsistencia registrar(RegistroAsistencia registro);

  boolean cerrarSesion(UUID sesionId, Instant instanteServidor);

  List<RegistroAsistencia> listarPorSesion(UUID sesionId);
}

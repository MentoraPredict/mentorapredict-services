package ec.edu.mentora.attendance.interfaces.rest;

import ec.edu.mentora.attendance.application.AsistenciaService;
import ec.edu.mentora.attendance.domain.EstadoAsistencia;
import ec.edu.mentora.attendance.domain.RegistroAsistencia;
import ec.edu.mentora.attendance.domain.SesionAsistencia;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@RestController
@RequestMapping("/v1")
public class AsistenciaController {

  private final AsistenciaService servicio;

  public AsistenciaController(AsistenciaService servicio) {
    this.servicio = servicio;
  }

  @PostMapping("/sesiones")
  @PreAuthorize("hasRole('DOC')")
  public ResponseEntity<SesionResponse> abrirSesion(
      @RequestHeader(value = "X-Tenant-Id", required = false) @Nullable UUID tenantId,
      @Valid @RequestBody AbrirSesionRequest request) {
    SesionAsistencia sesion = servicio.abrirSesion(tenantId, request.aulaId(), request.fecha());
    return ResponseEntity.status(HttpStatus.CREATED).body(SesionResponse.from(sesion));
  }

  @GetMapping("/sesiones/{sesionId}")
  @PreAuthorize("hasAnyRole('DOC', 'EST', 'REP', 'INS', 'AUT', 'ADM')")
  public SesionResponse obtenerSesion(
      @RequestHeader(value = "X-Tenant-Id", required = false) @Nullable UUID tenantId,
      @PathVariable UUID sesionId) {
    return SesionResponse.from(servicio.obtenerSesion(tenantId, sesionId));
  }

  @PostMapping("/sesiones/{sesionId}/cierre")
  @PreAuthorize("hasRole('DOC')")
  public SesionResponse cerrarSesion(
      @RequestHeader(value = "X-Tenant-Id", required = false) @Nullable UUID tenantId,
      @PathVariable UUID sesionId) {
    return SesionResponse.from(servicio.cerrarSesion(tenantId, sesionId));
  }

  @PostMapping("/asistencias")
  @PreAuthorize("hasRole('DOC')")
  public ResponseEntity<AsistenciaResponse> registrar(
      @RequestHeader(value = "X-Tenant-Id", required = false) @Nullable UUID tenantId,
      @Valid @RequestBody RegistrarAsistenciaRequest request) {
    RegistroAsistencia registro =
        servicio.registrar(tenantId, request.sesionId(), request.estudianteId(), request.estado());
    return ResponseEntity.status(HttpStatus.CREATED).body(AsistenciaResponse.from(registro));
  }

  @GetMapping("/sesiones/{sesionId}/asistencias")
  @PreAuthorize("hasAnyRole('DOC', 'EST', 'REP', 'INS', 'AUT', 'ADM')")
  public List<AsistenciaResponse> listar(
      @RequestHeader(value = "X-Tenant-Id", required = false) @Nullable UUID tenantId,
      @PathVariable UUID sesionId) {
    return servicio.listar(tenantId, sesionId).stream().map(AsistenciaResponse::from).toList();
  }

  public record AbrirSesionRequest(@NotNull UUID aulaId, @NotNull LocalDate fecha) {}

  public record RegistrarAsistenciaRequest(
      @NotNull UUID sesionId, @NotNull UUID estudianteId, @NotNull EstadoAsistencia estado) {}

  public record SesionResponse(
      UUID id,
      UUID aulaId,
      LocalDate fecha,
      String estado,
      Instant abiertaEn,
      @Nullable Instant cerradaEn) {
    static SesionResponse from(SesionAsistencia sesion) {
      return new SesionResponse(
          sesion.id(),
          sesion.aulaId(),
          sesion.fecha(),
          sesion.estado().name(),
          sesion.abiertaEn(),
          sesion.cerradaEn());
    }
  }

  public record AsistenciaResponse(
      UUID id, UUID sesionId, UUID estudianteId, EstadoAsistencia estado, Instant registradaEn) {
    static AsistenciaResponse from(RegistroAsistencia registro) {
      return new AsistenciaResponse(
          registro.id(),
          registro.sesionId(),
          registro.estudianteId(),
          registro.estado(),
          registro.registradaEn());
    }
  }
}

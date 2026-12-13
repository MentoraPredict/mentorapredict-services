package ec.edu.mentora.attendance.application;

import ec.edu.mentora.attendance.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.attendance.application.port.out.AsistenciaRepositoryPort;
import ec.edu.mentora.attendance.application.port.out.AsistenciaRepositoryPort.ConsultaAsistencia;
import ec.edu.mentora.attendance.application.port.out.AuditPort;
import ec.edu.mentora.attendance.application.port.out.AuditPort.AuditEntry;
import ec.edu.mentora.attendance.application.port.out.ReglasInasistenciaPort;
import ec.edu.mentora.attendance.domain.EstadoAsistencia;
import ec.edu.mentora.attendance.domain.RegistroAsistencia;
import ec.edu.mentora.attendance.domain.ReglaInasistencia;
import ec.edu.mentora.platform.tenant.TenantScope;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Attendance summaries computed from the explicit records of a date range. */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@Service
public class ResumenAsistenciaService {

  private static final int DEFAULT_PAGE_SIZE = 50;
  private static final int MAX_PAGE_SIZE = 200;

  private final AsistenciaRepositoryPort repositorio;
  private final ReglasInasistenciaPort reglas;
  private final AuditPort auditoria;
  private final ContextoAsistencia contexto;

  public ResumenAsistenciaService(
      AsistenciaRepositoryPort repositorio,
      ReglasInasistenciaPort reglas,
      AuditPort auditoria,
      ContextoAsistencia contexto) {
    this.repositorio = repositorio;
    this.reglas = reglas;
    this.auditoria = auditoria;
    this.contexto = contexto;
  }

  @Transactional
  public ResumenAsistencia obtener(@Nullable UUID tenantDeclarado, ConsultaResumenComando comando) {
    Actor actor = contexto.actor(tenantDeclarado);
    return TenantScope.enTenant(
        actor.tenantId(),
        () -> {
          contexto.autorizacion().exigirLecturaDeEstudiante(actor, comando.estudianteId());
          List<RegistroAsistencia> filas =
              registrosDeEstudiante(comando.estudianteId(), comando.desde(), comando.hasta());
          ResumenAsistencia resumen = calcular(comando, filas, reglasDe(actor.tenantId()));
          auditar(actor, "ATTENDANCE_SUMMARY_READ", comando.estudianteId());
          return resumen;
        });
  }

  @Transactional
  public PaginaResumenes listar(@Nullable UUID tenantDeclarado, ListaResumenComando comando) {
    Actor actor = contexto.actor(tenantDeclarado);
    return TenantScope.enTenant(actor.tenantId(), () -> pagina(actor, comando));
  }

  private PaginaResumenes pagina(Actor actor, ListaResumenComando comando) {
    if (comando.estudianteId() != null) {
      contexto.autorizacion().exigirLecturaDeEstudiante(actor, comando.estudianteId());
      List<RegistroAsistencia> filas =
          registrosDeEstudiante(comando.estudianteId(), comando.desde(), comando.hasta());
      ResumenAsistencia resumen =
          calcular(
              new ConsultaResumenComando(
                  comando.estudianteId(), null, comando.desde(), comando.hasta()),
              filas,
              reglasDe(actor.tenantId()));
      auditar(actor, "ATTENDANCE_SUMMARY_LIST_READ", comando.estudianteId());
      return new PaginaResumenes(List.of(resumen), "");
    }
    if (comando.aulaId() == null) {
      throw new IllegalArgumentException("A student or a classroom is required");
    }
    contexto.autorizacion().exigirLecturaDeAula(actor, comando.aulaId());
    return paginaDeAula(actor, comando, comando.aulaId());
  }

  private PaginaResumenes paginaDeAula(Actor actor, ListaResumenComando comando, UUID aulaId) {
    int limite = normalizarTamano(comando.pageSize());
    List<RegistroAsistencia> filas =
        repositorio.listarPorAula(
            new ConsultaAsistencia(
                aulaId, comando.desde(), comando.hasta(), Integer.MAX_VALUE, null));
    NavigableMap<UUID, List<RegistroAsistencia>> porEstudiante = agrupar(filas);
    UUID desde = cursor(comando.pageToken());
    List<ResumenAsistencia> resumenes = new ArrayList<>();
    ReglaInasistencia regla = reglasDe(actor.tenantId());
    for (Map.Entry<UUID, List<RegistroAsistencia>> entrada : porEstudiante.entrySet()) {
      if (desde != null && entrada.getKey().compareTo(desde) <= 0) {
        continue;
      }
      resumenes.add(
          calcular(
              new ConsultaResumenComando(
                  entrada.getKey(), aulaId, comando.desde(), comando.hasta()),
              entrada.getValue(),
              regla));
      if (resumenes.size() > limite) {
        break;
      }
    }
    auditar(actor, "ATTENDANCE_SUMMARY_LIST_READ", aulaId);
    return paginar(resumenes, limite);
  }

  private List<RegistroAsistencia> registrosDeEstudiante(
      UUID estudianteId, LocalDate desde, LocalDate hasta) {
    return repositorio.listarPorEstudiante(
        new ConsultaAsistencia(estudianteId, desde, hasta, Integer.MAX_VALUE, null));
  }

  private ReglaInasistencia reglasDe(UUID tenantId) {
    return reglas.buscar().orElseGet(() -> ReglaInasistencia.porDefecto(tenantId, contexto.now()));
  }

  private static NavigableMap<UUID, List<RegistroAsistencia>> agrupar(
      List<RegistroAsistencia> filas) {
    NavigableMap<UUID, List<RegistroAsistencia>> porEstudiante = new TreeMap<>();
    for (RegistroAsistencia fila : filas) {
      porEstudiante.computeIfAbsent(fila.estudianteId(), clave -> new ArrayList<>()).add(fila);
    }
    return porEstudiante;
  }

  private static ResumenAsistencia calcular(
      ConsultaResumenComando comando, List<RegistroAsistencia> filas, ReglaInasistencia regla) {
    int presentes = contar(filas, EstadoAsistencia.PRESENTE);
    int atrasos = contar(filas, EstadoAsistencia.ATRASO);
    int justificadas = contar(filas, EstadoAsistencia.FALTA_JUSTIFICADA);
    int injustificadas = contar(filas, EstadoAsistencia.FALTA_INJUSTIFICADA);
    int permisos = contar(filas, EstadoAsistencia.PERMISO);
    int total = filas.size();
    int porcentaje = porcentaje(presentes + atrasos + justificadas + permisos, total);
    int racha = racha(filas);
    return new ResumenAsistencia(
        comando.estudianteId(),
        comando.aulaId(),
        comando.desde(),
        comando.hasta(),
        total,
        presentes,
        atrasos,
        justificadas,
        injustificadas,
        permisos,
        porcentaje,
        racha,
        total > 0 && regla.enPreaviso(porcentaje),
        total > 0 && regla.enNivelCritico(porcentaje),
        regla.alcanzaAlerta(racha));
  }

  private static int porcentaje(int asistidos, int total) {
    return total == 0 ? 100 : (int) Math.round(asistidos * 100.0 / total);
  }

  private static int racha(List<RegistroAsistencia> filas) {
    List<RegistroAsistencia> ordenadas = new ArrayList<>(filas);
    ordenadas.sort(Comparator.comparing(RegistroAsistencia::registradaEn).reversed());
    int racha = 0;
    for (RegistroAsistencia fila : ordenadas) {
      if (fila.estado() != EstadoAsistencia.FALTA_INJUSTIFICADA) {
        break;
      }
      racha++;
    }
    return racha;
  }

  private static int contar(List<RegistroAsistencia> filas, EstadoAsistencia estado) {
    return (int) filas.stream().filter(fila -> fila.estado() == estado).count();
  }

  private static PaginaResumenes paginar(List<ResumenAsistencia> resumenes, int limite) {
    if (resumenes.size() <= limite) {
      return new PaginaResumenes(resumenes, "");
    }
    List<ResumenAsistencia> pagina = List.copyOf(resumenes.subList(0, limite));
    return new PaginaResumenes(pagina, pagina.get(limite - 1).estudianteId().toString());
  }

  private static int normalizarTamano(int pageSize) {
    if (pageSize <= 0) {
      return DEFAULT_PAGE_SIZE;
    }
    return Math.min(pageSize, MAX_PAGE_SIZE);
  }

  @Nullable
  private static UUID cursor(@Nullable String token) {
    if (token == null || token.isBlank()) {
      return null;
    }
    try {
      return UUID.fromString(token);
    } catch (RuntimeException exception) {
      throw new IllegalArgumentException("The page token is invalid", exception);
    }
  }

  private void auditar(Actor actor, String accion, UUID entidad) {
    auditoria.record(
        new AuditEntry(
            actor.tenantId(),
            actor.actorId(),
            null,
            accion,
            contexto.now(),
            Map.of("scope", entidad)));
  }
}

package ec.edu.mentora.attendance.application;

import ec.edu.mentora.attendance.application.ResultadoSincronizacion.EstadoSincronizacion;
import ec.edu.mentora.attendance.application.ResultadoSincronizacion.ResultadoItem;
import ec.edu.mentora.attendance.application.SincronizacionCommand.ItemSincronizacion;
import ec.edu.mentora.attendance.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.attendance.application.port.out.AsistenciaRepositoryPort;
import ec.edu.mentora.attendance.application.port.out.AsistenciaRepositoryPort.ConsultaAsistencia;
import ec.edu.mentora.attendance.application.port.out.AsistenciaRepositoryPort.CorreccionAsistencia;
import ec.edu.mentora.attendance.application.port.out.AsistenciaRepositoryPort.CursorAsistencia;
import ec.edu.mentora.attendance.application.port.out.AuditPort.AuditEntry;
import ec.edu.mentora.attendance.application.port.out.EventosAsistenciaPort;
import ec.edu.mentora.attendance.application.port.out.OutboxEvent;
import ec.edu.mentora.attendance.domain.EstadoAsistencia;
import ec.edu.mentora.attendance.domain.RegistroAsistencia;
import ec.edu.mentora.attendance.domain.SesionAsistencia;
import ec.edu.mentora.platform.tenant.TenantScope;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@Service
public class AsistenciaService {

  private static final int DEFAULT_PAGE_SIZE = 50;
  private static final int MAX_PAGE_SIZE = 200;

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
    return TenantScope.enTenant(actor.tenantId(), () -> abrir(actor, aulaId, fecha));
  }

  private SesionAsistencia abrir(Actor actor, UUID aulaId, LocalDate fecha) {
    contexto.autorizacion().exigirDocenteDeAula(actor, aulaId);
    Optional<SesionAsistencia> existente = repositorio.buscarSesionPorAulaYFecha(aulaId, fecha);
    if (existente.isPresent()) {
      return existente.get();
    }
    Instant ahora = contexto.now();
    SesionAsistencia propuesta =
        new SesionAsistencia(
            contexto.newId(),
            actor.tenantId(),
            aulaId,
            fecha,
            SesionAsistencia.EstadoSesion.ABIERTA,
            ahora,
            null);
    SesionAsistencia sesion = repositorio.abrirSesion(propuesta);
    if (sesion.id().equals(propuesta.id())) {
      publicarSesionAbierta(actor, sesion, ahora);
    }
    return sesion;
  }

  private void publicarSesionAbierta(Actor actor, SesionAsistencia sesion, Instant ahora) {
    eventos.publish(
        new OutboxEvent(
            actor.tenantId(),
            contexto.newId(),
            "SesionAsistencia",
            sesion.id(),
            "SesionAbierta",
            ahora,
            Map.of(
                "sesionId", sesion.id(),
                "aulaId", sesion.aulaId(),
                "fecha", sesion.fecha().toEpochDay(),
                "abiertaEn", ahora.toEpochMilli(),
                "abiertaPor", actor.actorId())));
    eventos.audit(
        entrada(
            actor,
            "ATTENDANCE_SESSION_OPENED",
            Map.of("sesionId", sesion.id(), "aulaId", sesion.aulaId())));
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

  /** Convenience overload that records without an Idempotency-Key nor device metadata. */
  @Transactional
  public RegistroAsistencia registrar(
      @Nullable UUID tenantDeclarado, UUID sesionId, UUID estudianteId, EstadoAsistencia estado) {
    return registrar(
        tenantDeclarado,
        new RegistroAsistenciaCommand(sesionId, estudianteId, estado, null, null, null));
  }

  @Transactional
  public RegistroAsistencia registrar(
      @Nullable UUID tenantDeclarado, RegistroAsistenciaCommand comando) {
    Actor actor = contexto.actor(tenantDeclarado);
    return TenantScope.enTenant(actor.tenantId(), () -> registrarEnSesion(actor, comando));
  }

  private RegistroAsistencia registrarEnSesion(Actor actor, RegistroAsistenciaCommand comando) {
    Optional<RegistroAsistencia> repetido = registroIdempotente(comando.idempotencyKey());
    if (repetido.isPresent()) {
      return repetido.get();
    }
    SesionAsistencia sesion = repositorio.obtenerSesion(comando.sesionId());
    contexto
        .autorizacion()
        .exigirRegistroDeAsistencia(actor, sesion.aulaId(), comando.estudianteId());
    repositorio.bloquearSesionAbierta(comando.sesionId());
    Instant ahora = contexto.now();
    RegistroAsistencia propuesto =
        new RegistroAsistencia(
            contexto.newId(),
            actor.tenantId(),
            comando.sesionId(),
            comando.estudianteId(),
            comando.estado(),
            ahora,
            0L,
            comando.dispositivoRegistradoEn(),
            comando.dispositivoOffsetMinutos());
    RegistroAsistencia registro = repositorio.registrar(propuesto);
    if (registro.id().equals(propuesto.id())) {
      publicarRegistro(actor, sesion, registro, ahora, "DOCENTE");
    }
    registrarIdempotencia(comando.idempotencyKey(), comando.sesionId(), registro.id());
    return registro;
  }

  private Optional<RegistroAsistencia> registroIdempotente(@Nullable String clave) {
    if (clave == null || clave.isBlank()) {
      return Optional.empty();
    }
    return repositorio
        .buscarIdempotencia(clave, "record")
        .flatMap(repositorio::buscarRegistroPorId);
  }

  private void registrarIdempotencia(@Nullable String clave, UUID sesionId, UUID registroId) {
    if (clave != null && !clave.isBlank()) {
      repositorio.registrarIdempotencia(clave, "record", sesionId, registroId);
    }
  }

  @SuppressWarnings("checkstyle:ParameterNumber")
  private void publicarRegistro(
      Actor actor,
      SesionAsistencia sesion,
      RegistroAsistencia registro,
      Instant ahora,
      String origen) {
    eventos.publish(
        new OutboxEvent(
            actor.tenantId(),
            contexto.newId(),
            "SesionAsistencia",
            sesion.id(),
            "AsistenciaRegistrada",
            ahora,
            Map.of(
                "sesionId", sesion.id(),
                "aulaId", sesion.aulaId(),
                "estudianteId", registro.estudianteId(),
                "estado", estadoAvro(registro.estado()),
                "registradoEn", ahora.toEpochMilli(),
                "origen", origen)));
    eventos.audit(
        entrada(
            actor,
            "ATTENDANCE_RECORDED",
            Map.of("sesionId", sesion.id(), "registroId", registro.id())));
  }

  @Transactional
  public RegistroAsistencia corregir(
      @Nullable UUID tenantDeclarado, CorreccionAsistenciaCommand comando) {
    Actor actor = contexto.actor(tenantDeclarado);
    return TenantScope.enTenant(actor.tenantId(), () -> corregirRegistro(actor, comando));
  }

  private RegistroAsistencia corregirRegistro(Actor actor, CorreccionAsistenciaCommand comando) {
    RegistroAsistencia actual = repositorio.obtenerRegistro(comando.registroId());
    SesionAsistencia sesion = repositorio.obtenerSesion(actual.sesionId());
    contexto.autorizacion().exigirDocenteDeAula(actor, sesion.aulaId());
    if (actual.estado() == comando.estado()) {
      return actual;
    }
    Instant ahora = contexto.now();
    RegistroAsistencia corregido =
        repositorio.corregir(
            new CorreccionAsistencia(
                comando.registroId(),
                comando.estado(),
                comando.versionEsperada(),
                ahora,
                comando.dispositivoRegistradoEn(),
                comando.dispositivoOffsetMinutos()));
    publicarRegistro(actor, sesion, corregido, ahora, "DOCENTE");
    eventos.audit(
        entrada(
            actor,
            "ATTENDANCE_CORRECTED",
            Map.of(
                "sesionId", sesion.id(),
                "registroId", corregido.id(),
                "version", corregido.version())));
    return corregido;
  }

  @Transactional
  public RegistroAsistencia obtenerRegistro(@Nullable UUID tenantDeclarado, UUID registroId) {
    Actor actor = contexto.actor(tenantDeclarado);
    return TenantScope.enTenant(actor.tenantId(), () -> leerRegistro(actor, registroId));
  }

  private RegistroAsistencia leerRegistro(Actor actor, UUID registroId) {
    RegistroAsistencia registro = repositorio.obtenerRegistro(registroId);
    SesionAsistencia sesion = repositorio.obtenerSesion(registro.sesionId());
    contexto.autorizacion().exigirLecturaDeAula(actor, sesion.aulaId());
    if (contexto.autorizacion().visibles(actor, List.of(registro)).isEmpty()) {
      throw new SecurityException("The actor cannot read this attendance record");
    }
    return registro;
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

  @Transactional
  public PaginaAsistencia listarSesion(
      @Nullable UUID tenantDeclarado, ConsultaSesionCommand comando) {
    Actor actor = contexto.actor(tenantDeclarado);
    return TenantScope.enTenant(actor.tenantId(), () -> paginaSesion(actor, comando));
  }

  private PaginaAsistencia paginaSesion(Actor actor, ConsultaSesionCommand comando) {
    SesionAsistencia sesion = repositorio.obtenerSesion(comando.sesionId());
    contexto.autorizacion().exigirLecturaDeAula(actor, sesion.aulaId());
    int limite = normalizarTamano(comando.pageSize());
    List<RegistroAsistencia> filas =
        repositorio.listarPorSesion(
            comando.sesionId(),
            comando.estado(),
            limite + 1,
            decodificarCursor(comando.pageToken()));
    List<RegistroAsistencia> visibles = contexto.autorizacion().visibles(actor, filas);
    eventos.audit(
        entrada(
            actor,
            "ATTENDANCE_LIST_READ",
            Map.of("sesionId", comando.sesionId(), "visibleRecords", visibles.size())));
    return paginar(visibles, limite);
  }

  @Transactional
  public PaginaAsistencia listarEstudiante(
      @Nullable UUID tenantDeclarado, ConsultaAsistenciaCommand comando) {
    Actor actor = contexto.actor(tenantDeclarado);
    return TenantScope.enTenant(
        actor.tenantId(),
        () -> {
          UUID estudianteId = comando.entidadId() == null ? actor.actorId() : comando.entidadId();
          contexto.autorizacion().exigirLecturaDeEstudiante(actor, estudianteId);
          return consultarRango(actor, comando.conEntidad(estudianteId), false);
        });
  }

  @Transactional
  public PaginaAsistencia listarAula(
      @Nullable UUID tenantDeclarado, ConsultaAsistenciaCommand comando) {
    Actor actor = contexto.actor(tenantDeclarado);
    return TenantScope.enTenant(
        actor.tenantId(),
        () -> {
          if (comando.entidadId() == null) {
            throw new IllegalArgumentException("The classroom is required");
          }
          contexto.autorizacion().exigirLecturaDeAula(actor, comando.entidadId());
          return consultarRango(actor, comando, true);
        });
  }

  private PaginaAsistencia consultarRango(
      Actor actor, ConsultaAsistenciaCommand comando, boolean porAula) {
    UUID entidadId = comando.entidadId();
    if (entidadId == null) {
      throw new IllegalArgumentException("The read requires its scope");
    }
    int limite = normalizarTamano(comando.pageSize());
    ConsultaAsistencia consulta =
        new ConsultaAsistencia(
            entidadId,
            comando.desde(),
            comando.hasta(),
            limite + 1,
            decodificarCursor(comando.pageToken()));
    List<RegistroAsistencia> filas =
        porAula ? repositorio.listarPorAula(consulta) : repositorio.listarPorEstudiante(consulta);
    List<RegistroAsistencia> visibles =
        porAula ? contexto.autorizacion().visibles(actor, filas) : filas;
    eventos.audit(
        entrada(
            actor,
            porAula ? "ATTENDANCE_CLASSROOM_READ" : "ATTENDANCE_STUDENT_READ",
            Map.of("registros", visibles.size())));
    return paginar(visibles, limite);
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
    if (repositorio.cerrarSesion(sesionId, ahora)) {
      publicarSesionCerrada(actor, sesion, ahora);
      eventos.audit(entrada(actor, "ATTENDANCE_SESSION_CLOSED", Map.of("sesionId", sesionId)));
    }
    return repositorio.obtenerSesion(sesionId);
  }

  private void publicarSesionCerrada(Actor actor, SesionAsistencia sesion, Instant ahora) {
    List<RegistroAsistencia> registros = repositorio.listarPorSesion(sesion.id());
    eventos.publish(
        new OutboxEvent(
            actor.tenantId(),
            contexto.newId(),
            "SesionAsistencia",
            sesion.id(),
            "SesionCerrada",
            ahora,
            Map.of(
                "sesionId", sesion.id(),
                "aulaId", sesion.aulaId(),
                "cerradaEn", ahora.toEpochMilli(),
                "cerradaPor", actor.actorId(),
                "totalRegistros", registros.size(),
                "presentes", contar(registros, EstadoAsistencia.PRESENTE),
                "ausentes", contar(registros, EstadoAsistencia.FALTA_INJUSTIFICADA),
                "atrasos", contar(registros, EstadoAsistencia.ATRASO))));
  }

  @Transactional
  public PaseRegistrado registrarPase(@Nullable UUID tenantDeclarado, PaseDeListaCommand comando) {
    Actor actor = contexto.actor(tenantDeclarado);
    return TenantScope.enTenant(actor.tenantId(), () -> registrarPaseEnSesion(actor, comando));
  }

  private PaseRegistrado registrarPaseEnSesion(Actor actor, PaseDeListaCommand comando) {
    SesionAsistencia sesion = abrir(actor, comando.aulaId(), comando.fecha());
    ResultadoSincronizacion resultado =
        sincronizarLote(
            actor,
            new SincronizacionCommand(sesion.id(), comando.idempotencyKey(), comando.items()));
    return new PaseRegistrado(sesion, resultado.replayed(), resultado.resultados());
  }

  @Transactional
  public ResultadoSincronizacion sincronizar(
      @Nullable UUID tenantDeclarado, SincronizacionCommand comando) {
    Actor actor = contexto.actor(tenantDeclarado);
    return TenantScope.enTenant(actor.tenantId(), () -> sincronizarLote(actor, comando));
  }

  private ResultadoSincronizacion sincronizarLote(Actor actor, SincronizacionCommand comando) {
    SesionAsistencia sesion = repositorio.obtenerSesion(comando.sesionId());
    contexto.autorizacion().exigirDocenteDeAula(actor, sesion.aulaId());
    boolean replayed =
        !repositorio.registrarIdempotencia(
            comando.idempotencyKey(), "sync", comando.sesionId(), null);
    Instant ahora = contexto.now();
    List<ResultadoItem> resultados = new ArrayList<>();
    for (ItemSincronizacion item : comando.items()) {
      resultados.add(sincronizarItem(actor, sesion, item, ahora, replayed));
    }
    eventos.audit(
        entrada(
            actor,
            "ATTENDANCE_SYNCHRONIZED",
            Map.of("sesionId", sesion.id(), "items", resultados.size(), "replayed", replayed)));
    return new ResultadoSincronizacion(replayed, resultados);
  }

  @SuppressWarnings("checkstyle:ParameterNumber")
  private ResultadoItem sincronizarItem(
      Actor actor,
      SesionAsistencia sesion,
      ItemSincronizacion item,
      Instant ahora,
      boolean replayed) {
    Optional<RegistroAsistencia> porCliente =
        repositorio.buscarRegistroPorId(item.clientRecordId());
    if (porCliente.isPresent()) {
      return resultadoExistente(porCliente.get(), item);
    }
    Optional<RegistroAsistencia> porEstudiante =
        repositorio.buscarRegistroDeEstudiante(sesion.id(), item.estudianteId());
    if (porEstudiante.isPresent()) {
      return resultadoExistente(porEstudiante.get(), item);
    }
    if (replayed) {
      return new ResultadoItem(item.estudianteId(), null, EstadoSincronizacion.CONFLICT);
    }
    contexto.autorizacion().exigirRegistroDeAsistencia(actor, sesion.aulaId(), item.estudianteId());
    RegistroAsistencia creado =
        repositorio.registrarSincronizado(
            new RegistroAsistencia(
                item.clientRecordId(),
                actor.tenantId(),
                sesion.id(),
                item.estudianteId(),
                item.estado(),
                ahora,
                0L,
                item.dispositivoRegistradoEn(),
                item.dispositivoOffsetMinutos()));
    if (!creado.id().equals(item.clientRecordId())) {
      return resultadoExistente(creado, item);
    }
    publicarRegistro(actor, sesion, creado, ahora, "DISPOSITIVO_AUTORIZADO");
    return new ResultadoItem(item.estudianteId(), creado.id(), EstadoSincronizacion.CREATED);
  }

  private static ResultadoItem resultadoExistente(
      RegistroAsistencia existente, ItemSincronizacion item) {
    EstadoSincronizacion estado =
        existente.estado() == item.estado()
            ? EstadoSincronizacion.ALREADY_RECORDED
            : EstadoSincronizacion.CONFLICT;
    return new ResultadoItem(item.estudianteId(), existente.id(), estado);
  }

  private static int contar(List<RegistroAsistencia> registros, EstadoAsistencia estado) {
    return (int) registros.stream().filter(registro -> registro.estado() == estado).count();
  }

  private static String estadoAvro(EstadoAsistencia estado) {
    return switch (estado) {
      case PRESENTE -> "PRESENTE";
      case ATRASO -> "ATRASO";
      case FALTA_INJUSTIFICADA -> "AUSENTE";
      case FALTA_JUSTIFICADA, PERMISO -> "JUSTIFICADO";
    };
  }

  private static int normalizarTamano(int pageSize) {
    if (pageSize <= 0) {
      return DEFAULT_PAGE_SIZE;
    }
    return Math.min(pageSize, MAX_PAGE_SIZE);
  }

  private static PaginaAsistencia paginar(List<RegistroAsistencia> filas, int limite) {
    if (filas.size() <= limite) {
      return new PaginaAsistencia(filas, "");
    }
    List<RegistroAsistencia> pagina = List.copyOf(filas.subList(0, limite));
    return new PaginaAsistencia(pagina, codificarCursor(pagina.get(limite - 1)));
  }

  private static String codificarCursor(RegistroAsistencia registro) {
    return registro.registradaEn().toEpochMilli() + ":" + registro.id();
  }

  @Nullable
  private static CursorAsistencia decodificarCursor(@Nullable String token) {
    if (token == null || token.isBlank()) {
      return null;
    }
    String[] partes = token.split(":", 2);
    if (partes.length != 2) {
      throw new IllegalArgumentException("The page token is invalid");
    }
    try {
      return new CursorAsistencia(
          Instant.ofEpochMilli(Long.parseLong(partes[0])), UUID.fromString(partes[1]));
    } catch (RuntimeException exception) {
      throw new IllegalArgumentException("The page token is invalid", exception);
    }
  }

  private AuditEntry entrada(Actor actor, String action, Map<String, Object> details) {
    return new AuditEntry(actor.tenantId(), actor.actorId(), null, action, contexto.now(), details);
  }
}

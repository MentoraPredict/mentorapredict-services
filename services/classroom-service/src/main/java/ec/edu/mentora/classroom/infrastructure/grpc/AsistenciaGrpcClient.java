package ec.edu.mentora.classroom.infrastructure.grpc;

import ec.edu.mentora.classroom.application.AsistenciaRemotaException;
import ec.edu.mentora.classroom.application.AsistenciaRemotaException.Codigo;
import ec.edu.mentora.classroom.application.asistencia.ActualizarReglasInasistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.ConsultarAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.ConsultarJustificacionesRemota;
import ec.edu.mentora.classroom.application.asistencia.ConsultarResumenRemota;
import ec.edu.mentora.classroom.application.asistencia.ConsultarResumenesRemota;
import ec.edu.mentora.classroom.application.asistencia.CorregirAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.CrearJustificacionRemota;
import ec.edu.mentora.classroom.application.asistencia.DecidirJustificacionRemota;
import ec.edu.mentora.classroom.application.asistencia.ItemSincronizacionRemota;
import ec.edu.mentora.classroom.application.asistencia.JustificacionRemota;
import ec.edu.mentora.classroom.application.asistencia.PaginaAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.PaginaJustificacionesRemota;
import ec.edu.mentora.classroom.application.asistencia.PaginaResumenesRemota;
import ec.edu.mentora.classroom.application.asistencia.PaseDeListaDetalleRemoto;
import ec.edu.mentora.classroom.application.asistencia.PaseDeListaRemoto;
import ec.edu.mentora.classroom.application.asistencia.PaseRegistradoRemoto;
import ec.edu.mentora.classroom.application.asistencia.RegistrarPaseDeListaRemota;
import ec.edu.mentora.classroom.application.asistencia.RegistroAsistenciaRemoto;
import ec.edu.mentora.classroom.application.asistencia.ReglasInasistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.ResultadoSincronizacionRemota;
import ec.edu.mentora.classroom.application.asistencia.ResultadoSincronizacionRemota.ResultadoItemRemoto;
import ec.edu.mentora.classroom.application.asistencia.ResumenAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.SincronizarAsistenciaRemota;
import ec.edu.mentora.classroom.application.port.out.AsistenciaRemota;
import ec.edu.mentora.contracts.attendance.v1.ApproveJustificationRequest;
import ec.edu.mentora.contracts.attendance.v1.AttendanceRecord;
import ec.edu.mentora.contracts.attendance.v1.AttendanceRules;
import ec.edu.mentora.contracts.attendance.v1.AttendanceServiceGrpc;
import ec.edu.mentora.contracts.attendance.v1.AttendanceState;
import ec.edu.mentora.contracts.attendance.v1.AttendanceSummary;
import ec.edu.mentora.contracts.attendance.v1.CorrectAttendanceRequest;
import ec.edu.mentora.contracts.attendance.v1.GetAttendanceRulesRequest;
import ec.edu.mentora.contracts.attendance.v1.GetAttendanceSummaryRequest;
import ec.edu.mentora.contracts.attendance.v1.GetSessionRequest;
import ec.edu.mentora.contracts.attendance.v1.Justification;
import ec.edu.mentora.contracts.attendance.v1.JustificationState;
import ec.edu.mentora.contracts.attendance.v1.ListAttendanceSummariesRequest;
import ec.edu.mentora.contracts.attendance.v1.ListClassroomAttendanceRequest;
import ec.edu.mentora.contracts.attendance.v1.ListJustificationsRequest;
import ec.edu.mentora.contracts.attendance.v1.ListSessionAttendanceRequest;
import ec.edu.mentora.contracts.attendance.v1.ListStudentAttendanceRequest;
import ec.edu.mentora.contracts.attendance.v1.RegisterRollCallItem;
import ec.edu.mentora.contracts.attendance.v1.RegisterRollCallRequest;
import ec.edu.mentora.contracts.attendance.v1.RejectJustificationRequest;
import ec.edu.mentora.contracts.attendance.v1.RequestJustificationRequest;
import ec.edu.mentora.contracts.attendance.v1.Session;
import ec.edu.mentora.contracts.attendance.v1.SyncAttendanceItem;
import ec.edu.mentora.contracts.attendance.v1.SyncAttendanceResult;
import ec.edu.mentora.contracts.attendance.v1.SyncRollCallRequest;
import ec.edu.mentora.contracts.attendance.v1.UpdateAttendanceRulesRequest;
import ec.edu.mentora.platform.correlation.CorrelationContext;
import io.grpc.ManagedChannel;
import io.grpc.Metadata;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.MetadataUtils;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/** gRPC output adapter: forwards the caller's token to attendance-service. */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@Component
class AsistenciaGrpcClient implements AsistenciaRemota {

  private static final Metadata.Key<String> AUTHORIZATION =
      Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);
  private static final Metadata.Key<String> CORRELATION =
      Metadata.Key.of("x-correlation-id", Metadata.ASCII_STRING_MARSHALLER);
  private static final int PAGE_SIZE_DETALLE = 500;

  private final ManagedChannel channel;
  private final PropiedadesAsistenciaGrpc properties;

  AsistenciaGrpcClient(ManagedChannel channel, PropiedadesAsistenciaGrpc properties) {
    this.channel = channel;
    this.properties = properties;
  }

  @Override
  public RegistroAsistenciaRemoto corregir(CorregirAsistenciaRemota comando) {
    return ejecutar(
        () -> {
          CorrectAttendanceRequest.Builder request =
              CorrectAttendanceRequest.newBuilder()
                  .setRecordId(comando.registroId().toString())
                  .setState(aEstado(comando.estado()))
                  .setExpectedVersion(comando.versionEsperada());
          if (comando.dispositivoRegistradoEn() != null) {
            request.setDeviceRecordedAt(comando.dispositivoRegistradoEn().toEpochMilli());
          }
          if (comando.dispositivoOffsetMinutos() != null) {
            request.setDeviceOffsetMinutes(comando.dispositivoOffsetMinutos());
          }
          return aRegistro(
              stub(comando.autorizacion()).correctAttendance(request.build()).getRecord());
        });
  }

  @Override
  public PaginaAsistenciaRemota consultar(ConsultarAsistenciaRemota comando) {
    return ejecutar(
        () ->
            switch (comando.tipo()) {
              case SESION -> aPaginaSesion(comando);
              case ESTUDIANTE -> aPaginaEstudiante(comando);
              case AULA -> aPaginaAula(comando);
            });
  }

  private PaginaAsistenciaRemota aPaginaSesion(ConsultarAsistenciaRemota comando) {
    ListSessionAttendanceRequest.Builder request =
        ListSessionAttendanceRequest.newBuilder()
            .setSessionId(comando.entidadId().toString())
            .setPageSize(comando.pageSize());
    if (comando.estado() != null && !comando.estado().isBlank()) {
      request.setState(aEstado(comando.estado()));
    }
    if (comando.pageToken() != null) {
      request.setPageToken(comando.pageToken());
    }
    var response = stub(comando.autorizacion()).listSessionAttendance(request.build());
    return new PaginaAsistenciaRemota(
        aRegistros(response.getRecordsList()), response.getNextPageToken());
  }

  private PaginaAsistenciaRemota aPaginaEstudiante(ConsultarAsistenciaRemota comando) {
    ListStudentAttendanceRequest.Builder request =
        ListStudentAttendanceRequest.newBuilder()
            .setStudentId(comando.entidadId().toString())
            .setPageSize(comando.pageSize());
    if (comando.desde() != null) {
      request.setFromDate(comando.desde().toString());
    }
    if (comando.hasta() != null) {
      request.setToDate(comando.hasta().toString());
    }
    if (comando.pageToken() != null) {
      request.setPageToken(comando.pageToken());
    }
    var response = stub(comando.autorizacion()).listStudentAttendance(request.build());
    return new PaginaAsistenciaRemota(
        aRegistros(response.getRecordsList()), response.getNextPageToken());
  }

  private PaginaAsistenciaRemota aPaginaAula(ConsultarAsistenciaRemota comando) {
    ListClassroomAttendanceRequest.Builder request =
        ListClassroomAttendanceRequest.newBuilder()
            .setClassroomId(comando.entidadId().toString())
            .setPageSize(comando.pageSize());
    if (comando.desde() != null) {
      request.setFromDate(comando.desde().toString());
    }
    if (comando.hasta() != null) {
      request.setToDate(comando.hasta().toString());
    }
    if (comando.pageToken() != null) {
      request.setPageToken(comando.pageToken());
    }
    var response = stub(comando.autorizacion()).listClassroomAttendance(request.build());
    return new PaginaAsistenciaRemota(
        aRegistros(response.getRecordsList()), response.getNextPageToken());
  }

  @Override
  public ResultadoSincronizacionRemota sincronizar(SincronizarAsistenciaRemota comando) {
    return ejecutar(
        () -> {
          SyncRollCallRequest.Builder request =
              SyncRollCallRequest.newBuilder()
                  .setSessionId(comando.sesionId().toString())
                  .setIdempotencyKey(comando.idempotencyKey());
          comando.items().forEach(item -> request.addItems(aItem(item)));
          var response = stub(comando.autorizacion()).syncRollCall(request.build());
          return new ResultadoSincronizacionRemota(
              response.getReplayed(),
              response.getResultsList().stream().map(AsistenciaGrpcClient::aResultado).toList());
        });
  }

  @Override
  public PaseRegistradoRemoto registrarPase(RegistrarPaseDeListaRemota comando) {
    return ejecutar(
        () -> {
          RegisterRollCallRequest.Builder request =
              RegisterRollCallRequest.newBuilder()
                  .setClassroomId(comando.aulaId().toString())
                  .setDate(comando.fecha().toString())
                  .setIdempotencyKey(comando.idempotencyKey());
          comando.items().forEach(item -> request.addItems(aPaseItem(item)));
          var response = stub(comando.autorizacion()).registerRollCall(request.build());
          return new PaseRegistradoRemoto(
              aPase(response.getSession()),
              response.getReplayed(),
              response.getResultsList().stream().map(AsistenciaGrpcClient::aResultado).toList());
        });
  }

  @Override
  public PaseDeListaDetalleRemoto obtenerDetalle(UUID sesionId, String autorizacion) {
    return ejecutar(
        () -> {
          AttendanceServiceGrpc.AttendanceServiceBlockingStub cliente = stub(autorizacion);
          PaseDeListaRemoto pase =
              aPase(
                  cliente
                      .getSession(
                          GetSessionRequest.newBuilder().setSessionId(sesionId.toString()).build())
                      .getSession());
          var registros =
              cliente.listSessionAttendance(
                  ListSessionAttendanceRequest.newBuilder()
                      .setSessionId(sesionId.toString())
                      .setPageSize(PAGE_SIZE_DETALLE)
                      .build());
          return new PaseDeListaDetalleRemoto(pase, aRegistros(registros.getRecordsList()));
        });
  }

  @Override
  public PaginaJustificacionesRemota listarJustificaciones(ConsultarJustificacionesRemota comando) {
    return ejecutar(
        () -> {
          ListJustificationsRequest.Builder request =
              ListJustificationsRequest.newBuilder().setPageSize(comando.pageSize());
          if (comando.estado() != null && !comando.estado().isBlank()) {
            request.setState(aJustificationState(comando.estado()));
          }
          if (comando.estudianteId() != null) {
            request.setStudentId(comando.estudianteId().toString());
          }
          if (comando.pageToken() != null) {
            request.setPageToken(comando.pageToken());
          }
          var response = stub(comando.autorizacion()).listJustifications(request.build());
          return new PaginaJustificacionesRemota(
              response.getJustificationsList().stream()
                  .map(AsistenciaGrpcClient::aJustificacion)
                  .toList(),
              response.getNextPageToken());
        });
  }

  @Override
  public JustificacionRemota crearJustificacion(CrearJustificacionRemota comando) {
    return ejecutar(
        () -> {
          RequestJustificationRequest request =
              RequestJustificationRequest.newBuilder()
                  .setRecordId(comando.asistenciaId().toString())
                  .setReason(comando.motivo())
                  .setEvidenceFileId(comando.archivoEvidenciaId())
                  .setIdempotencyKey(comando.idempotencyKey())
                  .build();
          return aJustificacion(
              stub(comando.autorizacion()).requestJustification(request).getJustification());
        });
  }

  @Override
  public JustificacionRemota decidirJustificacion(DecidirJustificacionRemota comando) {
    return ejecutar(
        () -> {
          AttendanceServiceGrpc.AttendanceServiceBlockingStub cliente =
              stub(comando.autorizacion());
          if (comando.aprobar()) {
            ApproveJustificationRequest request =
                ApproveJustificationRequest.newBuilder()
                    .setJustificationId(comando.id().toString())
                    .build();
            return aJustificacion(cliente.approveJustification(request).getJustification());
          }
          RejectJustificationRequest request =
              RejectJustificationRequest.newBuilder()
                  .setJustificationId(comando.id().toString())
                  .setRejectionReason(
                      comando.motivoRechazo() == null ? "" : comando.motivoRechazo())
                  .build();
          return aJustificacion(cliente.rejectJustification(request).getJustification());
        });
  }

  @Override
  public ReglasInasistenciaRemota obtenerReglas(String autorizacion) {
    return ejecutar(
        () ->
            aReglas(
                stub(autorizacion)
                    .getAttendanceRules(GetAttendanceRulesRequest.newBuilder().build())
                    .getRules()));
  }

  @Override
  public ReglasInasistenciaRemota actualizarReglas(ActualizarReglasInasistenciaRemota comando) {
    return ejecutar(
        () ->
            aReglas(
                stub(comando.autorizacion())
                    .updateAttendanceRules(
                        UpdateAttendanceRulesRequest.newBuilder()
                            .setCorrectionWindowDays(comando.diasCorreccion())
                            .setConsecutiveAbsenceAlertDays(comando.diasFaltaConsecutiva())
                            .setWarningThresholdPercentage(comando.umbralPreaviso())
                            .setCriticalThresholdPercentage(comando.umbralCritico())
                            .setExpectedVersion(comando.versionEsperada())
                            .build())
                    .getRules()));
  }

  @Override
  public ResumenAsistenciaRemota obtenerResumen(ConsultarResumenRemota comando) {
    return ejecutar(
        () -> {
          GetAttendanceSummaryRequest.Builder request =
              GetAttendanceSummaryRequest.newBuilder()
                  .setStudentId(comando.estudianteId().toString())
                  .setFromDate(comando.desde().toString())
                  .setToDate(comando.hasta().toString());
          if (comando.aulaId() != null) {
            request.setClassroomId(comando.aulaId().toString());
          }
          return aResumen(
              stub(comando.autorizacion()).getAttendanceSummary(request.build()).getSummary());
        });
  }

  @Override
  public PaginaResumenesRemota listarResumenes(ConsultarResumenesRemota comando) {
    return ejecutar(
        () -> {
          ListAttendanceSummariesRequest.Builder request =
              ListAttendanceSummariesRequest.newBuilder()
                  .setFromDate(comando.desde().toString())
                  .setToDate(comando.hasta().toString())
                  .setPageSize(comando.pageSize());
          if (comando.estudianteId() != null) {
            request.setStudentId(comando.estudianteId().toString());
          }
          if (comando.aulaId() != null) {
            request.setClassroomId(comando.aulaId().toString());
          }
          if (comando.pageToken() != null) {
            request.setPageToken(comando.pageToken());
          }
          var response = stub(comando.autorizacion()).listAttendanceSummaries(request.build());
          return new PaginaResumenesRemota(
              response.getSummariesList().stream().map(AsistenciaGrpcClient::aResumen).toList(),
              response.getNextPageToken());
        });
  }

  private static RegisterRollCallItem aPaseItem(ItemSincronizacionRemota item) {
    RegisterRollCallItem.Builder builder =
        RegisterRollCallItem.newBuilder()
            .setClientRecordId(item.clientRecordId().toString())
            .setStudentId(item.estudianteId().toString())
            .setState(aEstado(item.estado()));
    if (item.dispositivoRegistradoEn() != null) {
      builder.setDeviceRecordedAt(item.dispositivoRegistradoEn().toEpochMilli());
    }
    if (item.dispositivoOffsetMinutos() != null) {
      builder.setDeviceOffsetMinutes(item.dispositivoOffsetMinutos());
    }
    return builder.build();
  }

  private static JustificacionRemota aJustificacion(Justification item) {
    return new JustificacionRemota(
        UUID.fromString(item.getId()),
        UUID.fromString(item.getAttendanceRecordId()),
        UUID.fromString(item.getStudentId()),
        UUID.fromString(item.getRepresentativeId()),
        item.getReason(),
        item.getEvidenceFileId().isBlank() ? null : item.getEvidenceFileId(),
        sinPrefijo(item.getState().name(), "JUSTIFICATION_STATE_"),
        Instant.ofEpochMilli(item.getRequestedAt()),
        item.getReviewerId().isBlank() ? null : UUID.fromString(item.getReviewerId()),
        item.hasReviewedAt() ? Instant.ofEpochMilli(item.getReviewedAt()) : null,
        item.hasRejectionReason() ? item.getRejectionReason() : null);
  }

  private static ReglasInasistenciaRemota aReglas(AttendanceRules rules) {
    return new ReglasInasistenciaRemota(
        rules.getCorrectionWindowDays(),
        rules.getConsecutiveAbsenceAlertDays(),
        rules.getWarningThresholdPercentage(),
        rules.getCriticalThresholdPercentage(),
        rules.getVersion(),
        Instant.ofEpochMilli(rules.getUpdatedAt()),
        rules.getUpdatedBy().isBlank() ? null : UUID.fromString(rules.getUpdatedBy()));
  }

  private static ResumenAsistenciaRemota aResumen(AttendanceSummary summary) {
    return new ResumenAsistenciaRemota(
        UUID.fromString(summary.getStudentId()),
        summary.getClassroomId().isBlank() ? null : UUID.fromString(summary.getClassroomId()),
        LocalDate.parse(summary.getFromDate()),
        LocalDate.parse(summary.getToDate()),
        summary.getTotalRecords(),
        summary.getPresent(),
        summary.getLate(),
        summary.getJustifiedAbsence(),
        summary.getUnjustifiedAbsence(),
        summary.getPermission(),
        summary.getAttendancePercentage(),
        summary.getConsecutiveUnjustifiedAbsences(),
        summary.getWarning(),
        summary.getCritical(),
        summary.getAttendanceAlert());
  }

  private static JustificationState aJustificationState(String estado) {
    try {
      return JustificationState.valueOf("JUSTIFICATION_STATE_" + estado);
    } catch (IllegalArgumentException exception) {
      throw new AsistenciaRemotaException(Codigo.INVALIDO, "Unknown justification state " + estado);
    }
  }

  private AttendanceServiceGrpc.AttendanceServiceBlockingStub stub(String autorizacion) {
    Metadata headers = new Metadata();
    headers.put(AUTHORIZATION, normalizar(autorizacion));
    CorrelationContext.current()
        .filter(correlacion -> !correlacion.isBlank())
        .ifPresent(correlacion -> headers.put(CORRELATION, correlacion));
    return AttendanceServiceGrpc.newBlockingStub(channel)
        .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers))
        .withDeadlineAfter(properties.deadlineMs(), TimeUnit.MILLISECONDS);
  }

  private static String normalizar(String autorizacion) {
    if (autorizacion == null || autorizacion.isBlank()) {
      return "";
    }
    return autorizacion.startsWith("Bearer ") ? autorizacion : "Bearer " + autorizacion;
  }

  private static SyncAttendanceItem aItem(ItemSincronizacionRemota item) {
    SyncAttendanceItem.Builder builder =
        SyncAttendanceItem.newBuilder()
            .setClientRecordId(item.clientRecordId().toString())
            .setStudentId(item.estudianteId().toString())
            .setState(aEstado(item.estado()));
    if (item.dispositivoRegistradoEn() != null) {
      builder.setDeviceRecordedAt(item.dispositivoRegistradoEn().toEpochMilli());
    }
    if (item.dispositivoOffsetMinutos() != null) {
      builder.setDeviceOffsetMinutes(item.dispositivoOffsetMinutos());
    }
    return builder.build();
  }

  private static PaseDeListaRemoto aPase(Session session) {
    return new PaseDeListaRemoto(
        UUID.fromString(session.getId()),
        UUID.fromString(session.getClassroomId()),
        LocalDate.parse(session.getDate()),
        PaseDeListaRemoto.EstadoPaseRemoto.valueOf(
            sinPrefijo(session.getState().name(), "SESSION_STATE_")),
        Instant.ofEpochMilli(session.getOpenedAt()),
        session.hasClosedAt() ? Instant.ofEpochMilli(session.getClosedAt()) : null);
  }

  private static RegistroAsistenciaRemoto aRegistro(AttendanceRecord record) {
    return new RegistroAsistenciaRemoto(
        UUID.fromString(record.getId()),
        UUID.fromString(record.getSessionId()),
        UUID.fromString(record.getStudentId()),
        sinPrefijo(record.getState().name(), "ATTENDANCE_STATE_"),
        Instant.ofEpochMilli(record.getRecordedAt()),
        record.getVersion(),
        record.hasDeviceRecordedAt() ? Instant.ofEpochMilli(record.getDeviceRecordedAt()) : null,
        record.hasDeviceOffsetMinutes() ? record.getDeviceOffsetMinutes() : null);
  }

  private static List<RegistroAsistenciaRemoto> aRegistros(List<AttendanceRecord> records) {
    return records.stream().map(AsistenciaGrpcClient::aRegistro).toList();
  }

  private static ResultadoItemRemoto aResultado(SyncAttendanceResult result) {
    return new ResultadoItemRemoto(
        UUID.fromString(result.getStudentId()),
        result.getRecordId().isBlank() ? null : UUID.fromString(result.getRecordId()),
        sinPrefijo(result.getStatus().name(), "SYNC_STATUS_"));
  }

  private static String sinPrefijo(String valor, String prefijo) {
    return valor.startsWith(prefijo) ? valor.substring(prefijo.length()) : valor;
  }

  private static AttendanceState aEstado(String estado) {
    try {
      return AttendanceState.valueOf("ATTENDANCE_STATE_" + estado);
    } catch (IllegalArgumentException exception) {
      throw new AsistenciaRemotaException(Codigo.INVALIDO, "Unknown attendance state " + estado);
    }
  }

  @SuppressWarnings("checkstyle:ClassFanOutComplexity")
  private static <T> T ejecutar(Supplier<T> llamada) {
    try {
      return llamada.get();
    } catch (StatusRuntimeException exception) {
      throw traducir(exception);
    }
  }

  private static AsistenciaRemotaException traducir(StatusRuntimeException exception) {
    String detalle =
        exception.getStatus().getDescription() == null
            ? "attendance-service rejected the request"
            : exception.getStatus().getDescription();
    return switch (exception.getStatus().getCode()) {
      case NOT_FOUND -> new AsistenciaRemotaException(Codigo.NO_ENCONTRADO, detalle);
      case FAILED_PRECONDITION -> new AsistenciaRemotaException(Codigo.PRECONDICION, detalle);
      case ABORTED, ALREADY_EXISTS -> new AsistenciaRemotaException(Codigo.CONFLICTO, detalle);
      case PERMISSION_DENIED, UNAUTHENTICATED ->
          new AsistenciaRemotaException(Codigo.PROHIBIDO, detalle);
      case INVALID_ARGUMENT -> new AsistenciaRemotaException(Codigo.INVALIDO, detalle);
      case UNAVAILABLE, DEADLINE_EXCEEDED ->
          new AsistenciaRemotaException(Codigo.NO_DISPONIBLE, detalle);
      case UNIMPLEMENTED -> new AsistenciaRemotaException(Codigo.ERROR, detalle);
      default -> new AsistenciaRemotaException(Codigo.ERROR, detalle);
    };
  }
}

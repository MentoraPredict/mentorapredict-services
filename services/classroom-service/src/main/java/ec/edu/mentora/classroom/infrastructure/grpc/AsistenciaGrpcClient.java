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
import ec.edu.mentora.classroom.application.asistencia.ResumenAsistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.SincronizarAsistenciaRemota;
import ec.edu.mentora.classroom.application.port.out.AsistenciaRemota;
import ec.edu.mentora.contracts.attendance.v1.ApproveJustificationRequest;
import ec.edu.mentora.contracts.attendance.v1.AttendanceServiceGrpc;
import ec.edu.mentora.contracts.attendance.v1.CorrectAttendanceRequest;
import ec.edu.mentora.contracts.attendance.v1.GetAttendanceRulesRequest;
import ec.edu.mentora.contracts.attendance.v1.GetAttendanceSummaryRequest;
import ec.edu.mentora.contracts.attendance.v1.GetSessionRequest;
import ec.edu.mentora.contracts.attendance.v1.ListAttendanceSummariesRequest;
import ec.edu.mentora.contracts.attendance.v1.ListClassroomAttendanceRequest;
import ec.edu.mentora.contracts.attendance.v1.ListJustificationsRequest;
import ec.edu.mentora.contracts.attendance.v1.ListSessionAttendanceRequest;
import ec.edu.mentora.contracts.attendance.v1.ListStudentAttendanceRequest;
import ec.edu.mentora.contracts.attendance.v1.RegisterRollCallRequest;
import ec.edu.mentora.contracts.attendance.v1.RejectJustificationRequest;
import ec.edu.mentora.contracts.attendance.v1.RequestJustificationRequest;
import ec.edu.mentora.contracts.attendance.v1.SyncRollCallRequest;
import ec.edu.mentora.contracts.attendance.v1.UpdateAttendanceRulesRequest;
import ec.edu.mentora.platform.correlation.CorrelationContext;
import io.grpc.ManagedChannel;
import io.grpc.Metadata;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.MetadataUtils;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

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
                  .setState(AsistenciaGrpcMapper.aEstado(comando.estado()))
                  .setExpectedVersion(comando.versionEsperada());
          if (comando.dispositivoRegistradoEn() != null) {
            request.setDeviceRecordedAt(comando.dispositivoRegistradoEn().toEpochMilli());
          }
          if (comando.dispositivoOffsetMinutos() != null) {
            request.setDeviceOffsetMinutes(comando.dispositivoOffsetMinutos());
          }
          return AsistenciaGrpcMapper.aRegistro(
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
      request.setState(AsistenciaGrpcMapper.aEstado(comando.estado()));
    }
    if (comando.pageToken() != null) {
      request.setPageToken(comando.pageToken());
    }
    var response = stub(comando.autorizacion()).listSessionAttendance(request.build());
    return new PaginaAsistenciaRemota(
        AsistenciaGrpcMapper.aRegistros(response.getRecordsList()), response.getNextPageToken());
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
        AsistenciaGrpcMapper.aRegistros(response.getRecordsList()), response.getNextPageToken());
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
        AsistenciaGrpcMapper.aRegistros(response.getRecordsList()), response.getNextPageToken());
  }

  @Override
  public ResultadoSincronizacionRemota sincronizar(SincronizarAsistenciaRemota comando) {
    return ejecutar(
        () -> {
          SyncRollCallRequest.Builder request =
              SyncRollCallRequest.newBuilder()
                  .setSessionId(comando.sesionId().toString())
                  .setIdempotencyKey(comando.idempotencyKey());
          comando.items().forEach(item -> request.addItems(AsistenciaGrpcMapper.aItem(item)));
          var response = stub(comando.autorizacion()).syncRollCall(request.build());
          return new ResultadoSincronizacionRemota(
              response.getReplayed(),
              response.getResultsList().stream().map(AsistenciaGrpcMapper::aResultado).toList());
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
          comando.items().forEach(item -> request.addItems(AsistenciaGrpcMapper.aPaseItem(item)));
          var response = stub(comando.autorizacion()).registerRollCall(request.build());
          return new PaseRegistradoRemoto(
              AsistenciaGrpcMapper.aPase(response.getSession()),
              response.getReplayed(),
              response.getResultsList().stream().map(AsistenciaGrpcMapper::aResultado).toList());
        });
  }

  @Override
  public PaseDeListaDetalleRemoto obtenerDetalle(UUID sesionId, String autorizacion) {
    return ejecutar(
        () -> {
          AttendanceServiceGrpc.AttendanceServiceBlockingStub cliente = stub(autorizacion);
          PaseDeListaRemoto pase =
              AsistenciaGrpcMapper.aPase(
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
          return new PaseDeListaDetalleRemoto(
              pase, AsistenciaGrpcMapper.aRegistros(registros.getRecordsList()));
        });
  }

  @Override
  public PaginaJustificacionesRemota listarJustificaciones(ConsultarJustificacionesRemota comando) {
    return ejecutar(
        () -> {
          ListJustificationsRequest.Builder request =
              ListJustificationsRequest.newBuilder().setPageSize(comando.pageSize());
          if (comando.estado() != null && !comando.estado().isBlank()) {
            request.setState(AsistenciaGrpcMapper.aJustificationState(comando.estado()));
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
                  .map(AsistenciaGrpcMapper::aJustificacion)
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
          return AsistenciaGrpcMapper.aJustificacion(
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
            return AsistenciaGrpcMapper.aJustificacion(
                cliente.approveJustification(request).getJustification());
          }
          RejectJustificationRequest request =
              RejectJustificationRequest.newBuilder()
                  .setJustificationId(comando.id().toString())
                  .setRejectionReason(
                      comando.motivoRechazo() == null ? "" : comando.motivoRechazo())
                  .build();
          return AsistenciaGrpcMapper.aJustificacion(
                cliente.rejectJustification(request).getJustification());
        });
  }

  @Override
  public ReglasInasistenciaRemota obtenerReglas(String autorizacion) {
    return ejecutar(
        () ->
            AsistenciaGrpcMapper.aReglas(
                stub(autorizacion)
                    .getAttendanceRules(GetAttendanceRulesRequest.newBuilder().build())
                    .getRules()));
  }

  @Override
  public ReglasInasistenciaRemota actualizarReglas(ActualizarReglasInasistenciaRemota comando) {
    return ejecutar(
        () ->
            AsistenciaGrpcMapper.aReglas(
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
          return AsistenciaGrpcMapper.aResumen(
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
              response.getSummariesList().stream().map(AsistenciaGrpcMapper::aResumen).toList(),
              response.getNextPageToken());
        });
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

package ec.edu.mentora.attendance.infrastructure.grpc;

import ec.edu.mentora.attendance.application.ActualizarReglasCommand;
import ec.edu.mentora.attendance.application.AsistenciaService;
import ec.edu.mentora.attendance.application.ConsultaAsistenciaCommand;
import ec.edu.mentora.attendance.application.ConsultaJustificacionesComando;
import ec.edu.mentora.attendance.application.ConsultaResumenComando;
import ec.edu.mentora.attendance.application.ConsultaSesionCommand;
import ec.edu.mentora.attendance.application.CorreccionAsistenciaCommand;
import ec.edu.mentora.attendance.application.JustificationService;
import ec.edu.mentora.attendance.application.ListaResumenComando;
import ec.edu.mentora.attendance.application.PaginaAsistencia;
import ec.edu.mentora.attendance.application.PaginaJustificaciones;
import ec.edu.mentora.attendance.application.PaginaResumenes;
import ec.edu.mentora.attendance.application.PaseDeListaCommand;
import ec.edu.mentora.attendance.application.PaseRegistrado;
import ec.edu.mentora.attendance.application.RegistroAsistenciaCommand;
import ec.edu.mentora.attendance.application.ReglasInasistenciaService;
import ec.edu.mentora.attendance.application.ResultadoSincronizacion;
import ec.edu.mentora.attendance.application.ResumenAsistencia;
import ec.edu.mentora.attendance.application.ResumenAsistenciaService;
import ec.edu.mentora.attendance.application.SincronizacionCommand;
import ec.edu.mentora.attendance.application.SincronizacionCommand.ItemSincronizacion;
import ec.edu.mentora.attendance.application.port.out.EvidenceStoragePort.DownloadGrant;
import ec.edu.mentora.attendance.application.port.out.EvidenceStoragePort.UploadGrant;
import ec.edu.mentora.attendance.domain.Justification;
import ec.edu.mentora.attendance.domain.RegistroAsistencia;
import ec.edu.mentora.attendance.domain.ReglaInasistencia;
import ec.edu.mentora.attendance.domain.SesionAsistencia;
import ec.edu.mentora.contracts.attendance.v1.ApproveJustificationRequest;
import ec.edu.mentora.contracts.attendance.v1.ApproveJustificationResponse;
import ec.edu.mentora.contracts.attendance.v1.AttendanceServiceGrpc;
import ec.edu.mentora.contracts.attendance.v1.CloseSessionRequest;
import ec.edu.mentora.contracts.attendance.v1.CloseSessionResponse;
import ec.edu.mentora.contracts.attendance.v1.CorrectAttendanceRequest;
import ec.edu.mentora.contracts.attendance.v1.CorrectAttendanceResponse;
import ec.edu.mentora.contracts.attendance.v1.CreateEvidenceDownloadRequest;
import ec.edu.mentora.contracts.attendance.v1.CreateEvidenceDownloadResponse;
import ec.edu.mentora.contracts.attendance.v1.CreateEvidenceUploadRequest;
import ec.edu.mentora.contracts.attendance.v1.CreateEvidenceUploadResponse;
import ec.edu.mentora.contracts.attendance.v1.GetAttendanceRequest;
import ec.edu.mentora.contracts.attendance.v1.GetAttendanceResponse;
import ec.edu.mentora.contracts.attendance.v1.GetAttendanceRulesRequest;
import ec.edu.mentora.contracts.attendance.v1.GetAttendanceRulesResponse;
import ec.edu.mentora.contracts.attendance.v1.GetAttendanceSummaryRequest;
import ec.edu.mentora.contracts.attendance.v1.GetAttendanceSummaryResponse;
import ec.edu.mentora.contracts.attendance.v1.GetJustificationRequest;
import ec.edu.mentora.contracts.attendance.v1.GetJustificationResponse;
import ec.edu.mentora.contracts.attendance.v1.GetSessionRequest;
import ec.edu.mentora.contracts.attendance.v1.GetSessionResponse;
import ec.edu.mentora.contracts.attendance.v1.ListAttendanceSummariesRequest;
import ec.edu.mentora.contracts.attendance.v1.ListAttendanceSummariesResponse;
import ec.edu.mentora.contracts.attendance.v1.ListClassroomAttendanceRequest;
import ec.edu.mentora.contracts.attendance.v1.ListClassroomAttendanceResponse;
import ec.edu.mentora.contracts.attendance.v1.ListJustificationsRequest;
import ec.edu.mentora.contracts.attendance.v1.ListJustificationsResponse;
import ec.edu.mentora.contracts.attendance.v1.ListSessionAttendanceRequest;
import ec.edu.mentora.contracts.attendance.v1.ListSessionAttendanceResponse;
import ec.edu.mentora.contracts.attendance.v1.ListStudentAttendanceRequest;
import ec.edu.mentora.contracts.attendance.v1.ListStudentAttendanceResponse;
import ec.edu.mentora.contracts.attendance.v1.OpenSessionRequest;
import ec.edu.mentora.contracts.attendance.v1.OpenSessionResponse;
import ec.edu.mentora.contracts.attendance.v1.RecordAttendanceRequest;
import ec.edu.mentora.contracts.attendance.v1.RecordAttendanceResponse;
import ec.edu.mentora.contracts.attendance.v1.RegisterRollCallItem;
import ec.edu.mentora.contracts.attendance.v1.RegisterRollCallRequest;
import ec.edu.mentora.contracts.attendance.v1.RegisterRollCallResponse;
import ec.edu.mentora.contracts.attendance.v1.RejectJustificationRequest;
import ec.edu.mentora.contracts.attendance.v1.RejectJustificationResponse;
import ec.edu.mentora.contracts.attendance.v1.RequestJustificationRequest;
import ec.edu.mentora.contracts.attendance.v1.RequestJustificationResponse;
import ec.edu.mentora.contracts.attendance.v1.SyncAttendanceItem;
import ec.edu.mentora.contracts.attendance.v1.SyncRollCallRequest;
import ec.edu.mentora.contracts.attendance.v1.SyncRollCallResponse;
import ec.edu.mentora.contracts.attendance.v1.UpdateAttendanceRulesRequest;
import ec.edu.mentora.contracts.attendance.v1.UpdateAttendanceRulesResponse;
import io.grpc.stub.StreamObserver;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/** gRPC input adapter of the attendance use cases. */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@Component
class AttendanceGrpcService extends AttendanceServiceGrpc.AttendanceServiceImplBase {

  private final AsistenciaService asistencia;
  private final JustificationService justificaciones;
  private final ReglasInasistenciaService reglas;
  private final ResumenAsistenciaService resumenes;

  AttendanceGrpcService(
      AsistenciaService asistencia,
      JustificationService justificaciones,
      ReglasInasistenciaService reglas,
      ResumenAsistenciaService resumenes) {
    this.asistencia = asistencia;
    this.justificaciones = justificaciones;
    this.reglas = reglas;
    this.resumenes = resumenes;
  }

  @Override
  public void openSession(
      OpenSessionRequest request, StreamObserver<OpenSessionResponse> observer) {
    responder(
        observer,
        () -> {
          SesionAsistencia sesion =
              asistencia.abrirSesion(
                  null,
                  MapeadorGrpc.aUuid(request.getClassroomId(), "classroom id"),
                  MapeadorGrpc.aFecha(request.getDate()));
          return OpenSessionResponse.newBuilder().setSession(MapeadorGrpc.aProto(sesion)).build();
        });
  }

  @Override
  public void getSession(GetSessionRequest request, StreamObserver<GetSessionResponse> observer) {
    responder(
        observer,
        () ->
            GetSessionResponse.newBuilder()
                .setSession(
                    MapeadorGrpc.aProto(
                        asistencia.obtenerSesion(
                            null, MapeadorGrpc.aUuid(request.getSessionId(), "session id"))))
                .build());
  }

  @Override
  public void closeSession(
      CloseSessionRequest request, StreamObserver<CloseSessionResponse> observer) {
    responder(
        observer,
        () ->
            CloseSessionResponse.newBuilder()
                .setSession(
                    MapeadorGrpc.aProto(
                        asistencia.cerrarSesion(
                            null, MapeadorGrpc.aUuid(request.getSessionId(), "session id"))))
                .build());
  }

  @Override
  public void recordAttendance(
      RecordAttendanceRequest request, StreamObserver<RecordAttendanceResponse> observer) {
    responder(
        observer,
        () -> {
          RegistroAsistencia registro =
              asistencia.registrar(
                  null,
                  new RegistroAsistenciaCommand(
                      MapeadorGrpc.aUuid(request.getSessionId(), "session id"),
                      MapeadorGrpc.aUuid(request.getStudentId(), "student id"),
                      MapeadorGrpc.aDominio(request.getState()),
                      textoOpcional(request.hasIdempotencyKey(), request.getIdempotencyKey()),
                      instanteOpcional(
                          request.hasDeviceRecordedAt(), request.getDeviceRecordedAt()),
                      enteroOpcional(
                          request.hasDeviceOffsetMinutes(), request.getDeviceOffsetMinutes())));
          return RecordAttendanceResponse.newBuilder()
              .setRecord(MapeadorGrpc.aProto(registro))
              .build();
        });
  }

  @Override
  public void correctAttendance(
      CorrectAttendanceRequest request, StreamObserver<CorrectAttendanceResponse> observer) {
    responder(
        observer,
        () -> {
          RegistroAsistencia registro =
              asistencia.corregir(
                  null,
                  new CorreccionAsistenciaCommand(
                      MapeadorGrpc.aUuid(request.getRecordId(), "record id"),
                      MapeadorGrpc.aDominio(request.getState()),
                      request.getExpectedVersion(),
                      instanteOpcional(
                          request.hasDeviceRecordedAt(), request.getDeviceRecordedAt()),
                      enteroOpcional(
                          request.hasDeviceOffsetMinutes(), request.getDeviceOffsetMinutes())));
          return CorrectAttendanceResponse.newBuilder()
              .setRecord(MapeadorGrpc.aProto(registro))
              .build();
        });
  }

  @Override
  public void getAttendance(
      GetAttendanceRequest request, StreamObserver<GetAttendanceResponse> observer) {
    responder(
        observer,
        () ->
            GetAttendanceResponse.newBuilder()
                .setRecord(
                    MapeadorGrpc.aProto(
                        asistencia.obtenerRegistro(
                            null, MapeadorGrpc.aUuid(request.getRecordId(), "record id"))))
                .build());
  }

  @Override
  public void listSessionAttendance(
      ListSessionAttendanceRequest request,
      StreamObserver<ListSessionAttendanceResponse> observer) {
    responder(
        observer,
        () -> {
          PaginaAsistencia pagina =
              asistencia.listarSesion(
                  null,
                  new ConsultaSesionCommand(
                      MapeadorGrpc.aUuid(request.getSessionId(), "session id"),
                      MapeadorGrpc.aDominioOpcional(request.hasState(), request.getState()),
                      request.getPageSize(),
                      request.getPageToken()));
          return ListSessionAttendanceResponse.newBuilder()
              .addAllRecords(MapeadorGrpc.aProto(pagina))
              .setNextPageToken(pagina.siguientePagina())
              .build();
        });
  }

  @Override
  public void listStudentAttendance(
      ListStudentAttendanceRequest request,
      StreamObserver<ListStudentAttendanceResponse> observer) {
    responder(
        observer,
        () -> {
          PaginaAsistencia pagina =
              asistencia.listarEstudiante(
                  null,
                  new ConsultaAsistenciaCommand(
                      uuidOpcional(request.getStudentId(), "student id"),
                      MapeadorGrpc.aFecha(request.getFromDate()),
                      MapeadorGrpc.aFecha(request.getToDate()),
                      request.getPageSize(),
                      request.getPageToken()));
          return ListStudentAttendanceResponse.newBuilder()
              .addAllRecords(MapeadorGrpc.aProto(pagina))
              .setNextPageToken(pagina.siguientePagina())
              .build();
        });
  }

  @Override
  public void listClassroomAttendance(
      ListClassroomAttendanceRequest request,
      StreamObserver<ListClassroomAttendanceResponse> observer) {
    responder(
        observer,
        () -> {
          PaginaAsistencia pagina =
              asistencia.listarAula(
                  null,
                  new ConsultaAsistenciaCommand(
                      MapeadorGrpc.aUuid(request.getClassroomId(), "classroom id"),
                      MapeadorGrpc.aFecha(request.getFromDate()),
                      MapeadorGrpc.aFecha(request.getToDate()),
                      request.getPageSize(),
                      request.getPageToken()));
          return ListClassroomAttendanceResponse.newBuilder()
              .addAllRecords(MapeadorGrpc.aProto(pagina))
              .setNextPageToken(pagina.siguientePagina())
              .build();
        });
  }

  @Override
  public void syncRollCall(
      SyncRollCallRequest request, StreamObserver<SyncRollCallResponse> observer) {
    responder(
        observer,
        () -> {
          ResultadoSincronizacion resultado =
              asistencia.sincronizar(
                  null,
                  new SincronizacionCommand(
                      MapeadorGrpc.aUuid(request.getSessionId(), "session id"),
                      request.getIdempotencyKey(),
                      request.getItemsList().stream().map(AttendanceGrpcService::aItem).toList()));
          return SyncRollCallResponse.newBuilder()
              .addAllResults(MapeadorGrpc.aProto(resultado))
              .setReplayed(resultado.replayed())
              .build();
        });
  }

  private static ItemSincronizacion aItem(SyncAttendanceItem item) {
    return new ItemSincronizacion(
        MapeadorGrpc.aUuid(item.getClientRecordId(), "client record id"),
        MapeadorGrpc.aUuid(item.getStudentId(), "student id"),
        MapeadorGrpc.aDominio(item.getState()),
        instanteOpcional(item.hasDeviceRecordedAt(), item.getDeviceRecordedAt()),
        enteroOpcional(item.hasDeviceOffsetMinutes(), item.getDeviceOffsetMinutes()));
  }

  @Override
  public void registerRollCall(
      RegisterRollCallRequest request, StreamObserver<RegisterRollCallResponse> observer) {
    responder(
        observer,
        () -> {
          PaseRegistrado pase =
              asistencia.registrarPase(
                  null,
                  new PaseDeListaCommand(
                      MapeadorGrpc.aUuid(request.getClassroomId(), "classroom id"),
                      MapeadorGrpc.aFecha(request.getDate()),
                      request.getIdempotencyKey(),
                      request.getItemsList().stream()
                          .map(AttendanceGrpcService::aPaseItem)
                          .toList()));
          return RegisterRollCallResponse.newBuilder()
              .setSession(MapeadorGrpc.aProto(pase.sesion()))
              .addAllResults(MapeadorGrpc.aResultados(pase.resultados()))
              .setReplayed(pase.replayed())
              .build();
        });
  }

  private static ItemSincronizacion aPaseItem(RegisterRollCallItem item) {
    return new ItemSincronizacion(
        MapeadorGrpc.aUuid(item.getClientRecordId(), "client record id"),
        MapeadorGrpc.aUuid(item.getStudentId(), "student id"),
        MapeadorGrpc.aDominio(item.getState()),
        instanteOpcional(item.hasDeviceRecordedAt(), item.getDeviceRecordedAt()),
        enteroOpcional(item.hasDeviceOffsetMinutes(), item.getDeviceOffsetMinutes()));
  }

  @Override
  public void requestJustification(
      RequestJustificationRequest request, StreamObserver<RequestJustificationResponse> observer) {
    responder(
        observer,
        () -> {
          Justification item =
              justificaciones.request(
                  null,
                  MapeadorGrpc.aUuid(request.getRecordId(), "record id"),
                  request.getReason(),
                  textoOpcional(
                      !request.getEvidenceObjectKey().isBlank(), request.getEvidenceObjectKey()),
                  textoOpcional(
                      !request.getEvidenceFileId().isBlank(), request.getEvidenceFileId()),
                  textoOpcional(request.hasIdempotencyKey(), request.getIdempotencyKey()));
          return RequestJustificationResponse.newBuilder()
              .setJustification(MapeadorGrpc.aProto(item))
              .build();
        });
  }

  @Override
  public void getJustification(
      GetJustificationRequest request, StreamObserver<GetJustificationResponse> observer) {
    responder(
        observer,
        () ->
            GetJustificationResponse.newBuilder()
                .setJustification(
                    MapeadorGrpc.aProto(
                        justificaciones.get(
                            null,
                            MapeadorGrpc.aUuid(request.getJustificationId(), "justification id"))))
                .build());
  }

  @Override
  public void listJustifications(
      ListJustificationsRequest request, StreamObserver<ListJustificationsResponse> observer) {
    responder(
        observer,
        () -> {
          PaginaJustificaciones pagina =
              justificaciones.listar(
                  null,
                  new ConsultaJustificacionesComando(
                      request.hasState() ? MapeadorGrpc.aDominio(request.getState()) : null,
                      uuidOpcional(request.getStudentId(), "student id"),
                      request.getPageSize(),
                      request.getPageToken()));
          return ListJustificationsResponse.newBuilder()
              .addAllJustifications(
                  pagina.justificaciones().stream().map(MapeadorGrpc::aProto).toList())
              .setNextPageToken(pagina.siguiente())
              .build();
        });
  }

  @Override
  public void getAttendanceRules(
      GetAttendanceRulesRequest request, StreamObserver<GetAttendanceRulesResponse> observer) {
    responder(
        observer,
        () -> {
          ReglaInasistencia actual = reglas.obtener(null);
          return GetAttendanceRulesResponse.newBuilder()
              .setRules(MapeadorGrpc.aProto(actual))
              .build();
        });
  }

  @Override
  public void updateAttendanceRules(
      UpdateAttendanceRulesRequest request,
      StreamObserver<UpdateAttendanceRulesResponse> observer) {
    responder(
        observer,
        () -> {
          ReglaInasistencia actual =
              reglas.actualizar(
                  null,
                  new ActualizarReglasCommand(
                      request.getCorrectionWindowDays(),
                      request.getConsecutiveAbsenceAlertDays(),
                      request.getWarningThresholdPercentage(),
                      request.getCriticalThresholdPercentage(),
                      request.getExpectedVersion()));
          return UpdateAttendanceRulesResponse.newBuilder()
              .setRules(MapeadorGrpc.aProto(actual))
              .build();
        });
  }

  @Override
  public void getAttendanceSummary(
      GetAttendanceSummaryRequest request, StreamObserver<GetAttendanceSummaryResponse> observer) {
    responder(
        observer,
        () -> {
          ResumenAsistencia resumen =
              resumenes.obtener(
                  null,
                  new ConsultaResumenComando(
                      MapeadorGrpc.aUuid(request.getStudentId(), "student id"),
                      uuidOpcional(request.getClassroomId(), "classroom id"),
                      MapeadorGrpc.aFecha(request.getFromDate()),
                      MapeadorGrpc.aFecha(request.getToDate())));
          return GetAttendanceSummaryResponse.newBuilder()
              .setSummary(MapeadorGrpc.aProto(resumen))
              .build();
        });
  }

  @Override
  public void listAttendanceSummaries(
      ListAttendanceSummariesRequest request,
      StreamObserver<ListAttendanceSummariesResponse> observer) {
    responder(
        observer,
        () -> {
          PaginaResumenes pagina =
              resumenes.listar(
                  null,
                  new ListaResumenComando(
                      uuidOpcional(request.getStudentId(), "student id"),
                      uuidOpcional(request.getClassroomId(), "classroom id"),
                      MapeadorGrpc.aFecha(request.getFromDate()),
                      MapeadorGrpc.aFecha(request.getToDate()),
                      request.getPageSize(),
                      request.getPageToken()));
          return ListAttendanceSummariesResponse.newBuilder()
              .addAllSummaries(pagina.resumenes().stream().map(MapeadorGrpc::aProto).toList())
              .setNextPageToken(pagina.siguiente())
              .build();
        });
  }

  @Override
  public void approveJustification(
      ApproveJustificationRequest request, StreamObserver<ApproveJustificationResponse> observer) {
    responder(
        observer,
        () ->
            ApproveJustificationResponse.newBuilder()
                .setJustification(
                    MapeadorGrpc.aProto(
                        justificaciones.approve(
                            null,
                            MapeadorGrpc.aUuid(request.getJustificationId(), "justification id"))))
                .build());
  }

  @Override
  public void rejectJustification(
      RejectJustificationRequest request, StreamObserver<RejectJustificationResponse> observer) {
    responder(
        observer,
        () ->
            RejectJustificationResponse.newBuilder()
                .setJustification(
                    MapeadorGrpc.aProto(
                        justificaciones.reject(
                            null,
                            MapeadorGrpc.aUuid(request.getJustificationId(), "justification id"),
                            request.getRejectionReason())))
                .build());
  }

  @Override
  public void createEvidenceUpload(
      CreateEvidenceUploadRequest request, StreamObserver<CreateEvidenceUploadResponse> observer) {
    responder(
        observer,
        () -> {
          UploadGrant grant =
              justificaciones.createEvidenceUploadGrant(
                  null,
                  MapeadorGrpc.aUuid(request.getRecordId(), "record id"),
                  request.getContentType(),
                  request.getSize());
          return CreateEvidenceUploadResponse.newBuilder()
              .setObjectKey(grant.objectKey())
              .setUrl(grant.url())
              .setExpiresAt(grant.expiresAt().toEpochMilli())
              .setRequiredContentType(grant.requiredContentType())
              .build();
        });
  }

  @Override
  public void createEvidenceDownload(
      CreateEvidenceDownloadRequest request,
      StreamObserver<CreateEvidenceDownloadResponse> observer) {
    responder(
        observer,
        () -> {
          DownloadGrant grant =
              justificaciones.createEvidenceDownloadGrant(
                  null, MapeadorGrpc.aUuid(request.getJustificationId(), "justification id"));
          return CreateEvidenceDownloadResponse.newBuilder()
              .setUrl(grant.url())
              .setExpiresAt(grant.expiresAt().toEpochMilli())
              .build();
        });
  }

  private static <T> void responder(StreamObserver<T> observer, Supplier<T> trabajo) {
    try {
      T response = ContextoSeguridadGrpc.conAutenticacion(trabajo);
      observer.onNext(response);
      observer.onCompleted();
    } catch (RuntimeException exception) {
      observer.onError(CodigosGrpc.aEstado(exception));
    }
  }

  @Nullable
  private static String textoOpcional(boolean presente, String valor) {
    return presente && !valor.isBlank() ? valor : null;
  }

  @Nullable
  private static UUID uuidOpcional(String valor, String campo) {
    return valor == null || valor.isBlank() ? null : MapeadorGrpc.aUuid(valor, campo);
  }

  @Nullable
  private static Instant instanteOpcional(boolean presente, long valor) {
    return presente ? MapeadorGrpc.aInstante(valor) : null;
  }

  @Nullable
  private static Integer enteroOpcional(boolean presente, int valor) {
    return presente ? valor : null;
  }
}

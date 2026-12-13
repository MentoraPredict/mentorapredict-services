package ec.edu.mentora.attendance.infrastructure.grpc;

import ec.edu.mentora.attendance.application.ActualizarReglasCommand;
import ec.edu.mentora.attendance.application.AsistenciaService;
import ec.edu.mentora.attendance.application.ConsultaJustificacionesComando;
import ec.edu.mentora.attendance.application.ConsultaResumenComando;
import ec.edu.mentora.attendance.application.JustificationService;
import ec.edu.mentora.attendance.application.ListaResumenComando;
import ec.edu.mentora.attendance.application.PaginaJustificaciones;
import ec.edu.mentora.attendance.application.PaginaResumenes;
import ec.edu.mentora.attendance.application.ReglasInasistenciaService;
import ec.edu.mentora.attendance.application.ResumenAsistencia;
import ec.edu.mentora.attendance.application.ResumenAsistenciaService;
import ec.edu.mentora.attendance.domain.Justification;
import ec.edu.mentora.attendance.domain.ReglaInasistencia;
import ec.edu.mentora.contracts.attendance.v1.ApproveJustificationRequest;
import ec.edu.mentora.contracts.attendance.v1.ApproveJustificationResponse;
import ec.edu.mentora.contracts.attendance.v1.GetAttendanceRulesRequest;
import ec.edu.mentora.contracts.attendance.v1.GetAttendanceRulesResponse;
import ec.edu.mentora.contracts.attendance.v1.GetAttendanceSummaryRequest;
import ec.edu.mentora.contracts.attendance.v1.GetAttendanceSummaryResponse;
import ec.edu.mentora.contracts.attendance.v1.GetJustificationRequest;
import ec.edu.mentora.contracts.attendance.v1.GetJustificationResponse;
import ec.edu.mentora.contracts.attendance.v1.ListAttendanceSummariesRequest;
import ec.edu.mentora.contracts.attendance.v1.ListAttendanceSummariesResponse;
import ec.edu.mentora.contracts.attendance.v1.ListJustificationsRequest;
import ec.edu.mentora.contracts.attendance.v1.ListJustificationsResponse;
import ec.edu.mentora.contracts.attendance.v1.RejectJustificationRequest;
import ec.edu.mentora.contracts.attendance.v1.RejectJustificationResponse;
import ec.edu.mentora.contracts.attendance.v1.RequestJustificationRequest;
import ec.edu.mentora.contracts.attendance.v1.RequestJustificationResponse;
import ec.edu.mentora.contracts.attendance.v1.UpdateAttendanceRulesRequest;
import ec.edu.mentora.contracts.attendance.v1.UpdateAttendanceRulesResponse;
import io.grpc.stub.StreamObserver;
import org.springframework.stereotype.Component;

/** gRPC input adapter of the attendance use cases. */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@Component
class AttendanceGrpcService extends AttendanceGrpcServiceBase {

  private final JustificationService justificaciones;
  private final ReglasInasistenciaService reglas;
  private final ResumenAsistenciaService resumenes;

  AttendanceGrpcService(
      AsistenciaService asistencia,
      JustificationService justificaciones,
      ReglasInasistenciaService reglas,
      ResumenAsistenciaService resumenes) {
    super(asistencia, justificaciones, reglas, resumenes);
    this.justificaciones = justificaciones;
    this.reglas = reglas;
    this.resumenes = resumenes;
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
}

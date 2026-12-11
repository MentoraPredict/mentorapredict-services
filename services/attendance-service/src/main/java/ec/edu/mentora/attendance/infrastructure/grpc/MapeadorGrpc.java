package ec.edu.mentora.attendance.infrastructure.grpc;

import ec.edu.mentora.attendance.application.JustificacionListada;
import ec.edu.mentora.attendance.application.PaginaAsistencia;
import ec.edu.mentora.attendance.application.ResultadoSincronizacion;
import ec.edu.mentora.attendance.application.ResultadoSincronizacion.EstadoSincronizacion;
import ec.edu.mentora.attendance.application.ResumenAsistencia;
import ec.edu.mentora.attendance.domain.EstadoAsistencia;
import ec.edu.mentora.attendance.domain.Justification;
import ec.edu.mentora.attendance.domain.RegistroAsistencia;
import ec.edu.mentora.attendance.domain.ReglaInasistencia;
import ec.edu.mentora.attendance.domain.SesionAsistencia;
import ec.edu.mentora.contracts.attendance.v1.AttendanceRecord;
import ec.edu.mentora.contracts.attendance.v1.AttendanceRules;
import ec.edu.mentora.contracts.attendance.v1.AttendanceState;
import ec.edu.mentora.contracts.attendance.v1.AttendanceSummary;
import ec.edu.mentora.contracts.attendance.v1.JustificationState;
import ec.edu.mentora.contracts.attendance.v1.Session;
import ec.edu.mentora.contracts.attendance.v1.SessionState;
import ec.edu.mentora.contracts.attendance.v1.SyncAttendanceResult;
import ec.edu.mentora.contracts.attendance.v1.SyncStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Converts between the domain records and the generated Protobuf messages. */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
final class MapeadorGrpc {

  private MapeadorGrpc() {}

  static Session aProto(SesionAsistencia sesion) {
    Session.Builder builder =
        Session.newBuilder()
            .setId(sesion.id().toString())
            .setClassroomId(sesion.aulaId().toString())
            .setDate(sesion.fecha().toString())
            .setState(
                sesion.estado() == SesionAsistencia.EstadoSesion.ABIERTA
                    ? SessionState.SESSION_STATE_ABIERTA
                    : SessionState.SESSION_STATE_CERRADA)
            .setOpenedAt(sesion.abiertaEn().toEpochMilli());
    if (sesion.cerradaEn() != null) {
      builder.setClosedAt(sesion.cerradaEn().toEpochMilli());
    }
    return builder.build();
  }

  static AttendanceRecord aProto(RegistroAsistencia registro) {
    AttendanceRecord.Builder builder =
        AttendanceRecord.newBuilder()
            .setId(registro.id().toString())
            .setSessionId(registro.sesionId().toString())
            .setStudentId(registro.estudianteId().toString())
            .setState(aProto(registro.estado()))
            .setRecordedAt(registro.registradaEn().toEpochMilli())
            .setVersion(registro.version());
    if (registro.dispositivoRegistradoEn() != null) {
      builder.setDeviceRecordedAt(registro.dispositivoRegistradoEn().toEpochMilli());
    }
    if (registro.dispositivoOffsetMinutos() != null) {
      builder.setDeviceOffsetMinutes(registro.dispositivoOffsetMinutos());
    }
    return builder.build();
  }

  static ec.edu.mentora.contracts.attendance.v1.Justification aProto(Justification item) {
    return aProto(item, null);
  }

  static ec.edu.mentora.contracts.attendance.v1.Justification aProto(
      Justification item, @Nullable UUID studentId) {
    ec.edu.mentora.contracts.attendance.v1.Justification.Builder builder =
        ec.edu.mentora.contracts.attendance.v1.Justification.newBuilder()
            .setId(item.id().toString())
            .setAttendanceRecordId(item.attendanceRecordId().toString())
            .setRepresentativeId(item.representativeId().toString())
            .setReason(item.reason())
            .setEvidenceObjectKey(item.evidenceObjectKey() == null ? "" : item.evidenceObjectKey())
            .setState(aProto(item.status()))
            .setRequestedAt(item.requestedAt().toEpochMilli())
            .setEvidenceFileId(item.evidenceFileId() == null ? "" : item.evidenceFileId())
            .setStudentId(studentId == null ? "" : studentId.toString());
    if (item.reviewerId() != null) {
      builder.setReviewerId(item.reviewerId().toString());
    }
    if (item.reviewedAt() != null) {
      builder.setReviewedAt(item.reviewedAt().toEpochMilli());
    }
    if (item.rejectionReason() != null) {
      builder.setRejectionReason(item.rejectionReason());
    }
    return builder.build();
  }

  static ec.edu.mentora.contracts.attendance.v1.Justification aProto(JustificacionListada item) {
    return aProto(item.justificacion(), item.estudianteId());
  }

  static AttendanceRules aProto(ReglaInasistencia regla) {
    AttendanceRules.Builder builder =
        AttendanceRules.newBuilder()
            .setCorrectionWindowDays(regla.diasCorreccion())
            .setConsecutiveAbsenceAlertDays(regla.diasFaltaConsecutiva())
            .setWarningThresholdPercentage(regla.umbralPreaviso())
            .setCriticalThresholdPercentage(regla.umbralCritico())
            .setVersion(regla.version())
            .setUpdatedAt(regla.actualizadaEn().toEpochMilli());
    if (regla.actualizadaPor() != null) {
      builder.setUpdatedBy(regla.actualizadaPor().toString());
    }
    return builder.build();
  }

  static AttendanceSummary aProto(ResumenAsistencia resumen) {
    return AttendanceSummary.newBuilder()
        .setStudentId(resumen.estudianteId().toString())
        .setClassroomId(resumen.aulaId() == null ? "" : resumen.aulaId().toString())
        .setFromDate(resumen.desde().toString())
        .setToDate(resumen.hasta().toString())
        .setTotalRecords(resumen.totalRegistros())
        .setPresent(resumen.presentes())
        .setLate(resumen.atrasos())
        .setJustifiedAbsence(resumen.faltasJustificadas())
        .setUnjustifiedAbsence(resumen.faltasInjustificadas())
        .setPermission(resumen.permisos())
        .setAttendancePercentage(resumen.porcentajeAsistencia())
        .setConsecutiveUnjustifiedAbsences(resumen.faltasConsecutivas())
        .setWarning(resumen.preaviso())
        .setCritical(resumen.critico())
        .setAttendanceAlert(resumen.alertaAusentismo())
        .build();
  }

  static List<AttendanceRecord> aProto(PaginaAsistencia pagina) {
    return pagina.registros().stream().map(MapeadorGrpc::aProto).toList();
  }

  static List<SyncAttendanceResult> aProto(ResultadoSincronizacion resultado) {
    return resultado.resultados().stream().map(MapeadorGrpc::aProto).toList();
  }

  static List<SyncAttendanceResult> aResultados(
      List<ResultadoSincronizacion.ResultadoItem> resultados) {
    return resultados.stream().map(MapeadorGrpc::aProto).toList();
  }

  private static SyncAttendanceResult aProto(ResultadoSincronizacion.ResultadoItem item) {
    SyncAttendanceResult.Builder builder =
        SyncAttendanceResult.newBuilder()
            .setStudentId(item.estudianteId().toString())
            .setStatus(aProto(item.estado()));
    if (item.registroId() != null) {
      builder.setRecordId(item.registroId().toString());
    }
    return builder.build();
  }

  static AttendanceState aProto(EstadoAsistencia estado) {
    return switch (estado) {
      case PRESENTE -> AttendanceState.ATTENDANCE_STATE_PRESENTE;
      case ATRASO -> AttendanceState.ATTENDANCE_STATE_ATRASO;
      case FALTA_JUSTIFICADA -> AttendanceState.ATTENDANCE_STATE_FALTA_JUSTIFICADA;
      case FALTA_INJUSTIFICADA -> AttendanceState.ATTENDANCE_STATE_FALTA_INJUSTIFICADA;
      case PERMISO -> AttendanceState.ATTENDANCE_STATE_PERMISO;
    };
  }

  static SyncStatus aProto(EstadoSincronizacion estado) {
    return switch (estado) {
      case CREATED -> SyncStatus.SYNC_STATUS_CREATED;
      case ALREADY_RECORDED -> SyncStatus.SYNC_STATUS_ALREADY_RECORDED;
      case CONFLICT -> SyncStatus.SYNC_STATUS_CONFLICT;
    };
  }

  static JustificationState aProto(Justification.Status status) {
    return switch (status) {
      case REQUESTED -> JustificationState.JUSTIFICATION_STATE_REQUESTED;
      case APPROVED -> JustificationState.JUSTIFICATION_STATE_APPROVED;
      case REJECTED -> JustificationState.JUSTIFICATION_STATE_REJECTED;
    };
  }

  static Justification.Status aDominio(JustificationState estado) {
    return switch (estado) {
      case JUSTIFICATION_STATE_REQUESTED -> Justification.Status.REQUESTED;
      case JUSTIFICATION_STATE_APPROVED -> Justification.Status.APPROVED;
      case JUSTIFICATION_STATE_REJECTED -> Justification.Status.REJECTED;
      case JUSTIFICATION_STATE_UNSPECIFIED, UNRECOGNIZED ->
          throw new IllegalArgumentException("An explicit justification state is required");
    };
  }

  static EstadoAsistencia aDominio(AttendanceState estado) {
    return switch (estado) {
      case ATTENDANCE_STATE_PRESENTE -> EstadoAsistencia.PRESENTE;
      case ATTENDANCE_STATE_ATRASO -> EstadoAsistencia.ATRASO;
      case ATTENDANCE_STATE_FALTA_JUSTIFICADA -> EstadoAsistencia.FALTA_JUSTIFICADA;
      case ATTENDANCE_STATE_FALTA_INJUSTIFICADA -> EstadoAsistencia.FALTA_INJUSTIFICADA;
      case ATTENDANCE_STATE_PERMISO -> EstadoAsistencia.PERMISO;
      case ATTENDANCE_STATE_UNSPECIFIED, UNRECOGNIZED ->
          throw new IllegalArgumentException("An explicit attendance state is required");
    };
  }

  @Nullable
  static EstadoAsistencia aDominioOpcional(boolean presente, AttendanceState estado) {
    return presente ? aDominio(estado) : null;
  }

  static UUID aUuid(String value, String field) {
    try {
      return UUID.fromString(value);
    } catch (RuntimeException exception) {
      throw new IllegalArgumentException("The " + field + " is not a valid identifier", exception);
    }
  }

  static LocalDate aFecha(String value) {
    try {
      return LocalDate.parse(value);
    } catch (RuntimeException exception) {
      throw new IllegalArgumentException("The date is not ISO-8601", exception);
    }
  }

  static Instant aInstante(long epochMillis) {
    return Instant.ofEpochMilli(epochMillis);
  }
}

package ec.edu.mentora.classroom.infrastructure.grpc;

import ec.edu.mentora.classroom.application.AsistenciaRemotaException;
import ec.edu.mentora.classroom.application.AsistenciaRemotaException.Codigo;
import ec.edu.mentora.classroom.application.asistencia.ItemSincronizacionRemota;
import ec.edu.mentora.classroom.application.asistencia.JustificacionRemota;
import ec.edu.mentora.classroom.application.asistencia.PaseDeListaRemoto;
import ec.edu.mentora.classroom.application.asistencia.RegistroAsistenciaRemoto;
import ec.edu.mentora.classroom.application.asistencia.ReglasInasistenciaRemota;
import ec.edu.mentora.classroom.application.asistencia.ResultadoSincronizacionRemota.ResultadoItemRemoto;
import ec.edu.mentora.classroom.application.asistencia.ResumenAsistenciaRemota;
import ec.edu.mentora.contracts.attendance.v1.AttendanceRecord;
import ec.edu.mentora.contracts.attendance.v1.AttendanceRules;
import ec.edu.mentora.contracts.attendance.v1.AttendanceState;
import ec.edu.mentora.contracts.attendance.v1.AttendanceSummary;
import ec.edu.mentora.contracts.attendance.v1.Justification;
import ec.edu.mentora.contracts.attendance.v1.JustificationState;
import ec.edu.mentora.contracts.attendance.v1.RegisterRollCallItem;
import ec.edu.mentora.contracts.attendance.v1.Session;
import ec.edu.mentora.contracts.attendance.v1.SyncAttendanceItem;
import ec.edu.mentora.contracts.attendance.v1.SyncAttendanceResult;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Converts between the attendance gRPC contract and classroom application models. */
final class AsistenciaGrpcMapper {

  private AsistenciaGrpcMapper() {}

  static RegisterRollCallItem aPaseItem(ItemSincronizacionRemota item) {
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

  static JustificacionRemota aJustificacion(Justification item) {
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

  static ReglasInasistenciaRemota aReglas(AttendanceRules rules) {
    return new ReglasInasistenciaRemota(
        rules.getCorrectionWindowDays(),
        rules.getConsecutiveAbsenceAlertDays(),
        rules.getWarningThresholdPercentage(),
        rules.getCriticalThresholdPercentage(),
        rules.getVersion(),
        Instant.ofEpochMilli(rules.getUpdatedAt()),
        rules.getUpdatedBy().isBlank() ? null : UUID.fromString(rules.getUpdatedBy()));
  }

  static ResumenAsistenciaRemota aResumen(AttendanceSummary summary) {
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

  static JustificationState aJustificationState(String estado) {
    try {
      return JustificationState.valueOf("JUSTIFICATION_STATE_" + estado);
    } catch (IllegalArgumentException exception) {
      throw new AsistenciaRemotaException(Codigo.INVALIDO, "Unknown justification state " + estado);
    }
  }

  static SyncAttendanceItem aItem(ItemSincronizacionRemota item) {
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

  static PaseDeListaRemoto aPase(Session session) {
    return new PaseDeListaRemoto(
        UUID.fromString(session.getId()),
        UUID.fromString(session.getClassroomId()),
        LocalDate.parse(session.getDate()),
        PaseDeListaRemoto.EstadoPaseRemoto.valueOf(
            sinPrefijo(session.getState().name(), "SESSION_STATE_")),
        Instant.ofEpochMilli(session.getOpenedAt()),
        session.hasClosedAt() ? Instant.ofEpochMilli(session.getClosedAt()) : null);
  }

  static RegistroAsistenciaRemoto aRegistro(AttendanceRecord record) {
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

  static List<RegistroAsistenciaRemoto> aRegistros(List<AttendanceRecord> records) {
    return records.stream().map(AsistenciaGrpcMapper::aRegistro).toList();
  }

  static ResultadoItemRemoto aResultado(SyncAttendanceResult result) {
    return new ResultadoItemRemoto(
        UUID.fromString(result.getStudentId()),
        result.getRecordId().isBlank() ? null : UUID.fromString(result.getRecordId()),
        sinPrefijo(result.getStatus().name(), "SYNC_STATUS_"));
  }

  static String sinPrefijo(String valor, String prefijo) {
    return valor.startsWith(prefijo) ? valor.substring(prefijo.length()) : valor;
  }

  static AttendanceState aEstado(String estado) {
    try {
      return AttendanceState.valueOf("ATTENDANCE_STATE_" + estado);
    } catch (IllegalArgumentException exception) {
      throw new AsistenciaRemotaException(Codigo.INVALIDO, "Unknown attendance state " + estado);
    }
  }
}

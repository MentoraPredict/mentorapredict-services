package ec.edu.mentora.attendance.domain;

/** Explicit attendance states; a missing record is not an absence. */
public enum EstadoAsistencia {
  PRESENTE,
  ATRASO,
  FALTA_JUSTIFICADA,
  FALTA_INJUSTIFICADA,
  PERMISO
}

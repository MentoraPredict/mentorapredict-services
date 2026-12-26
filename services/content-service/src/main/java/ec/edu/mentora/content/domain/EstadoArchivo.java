package ec.edu.mentora.content.domain;

/** Revision state projected from file-service events for a referenced file. */
public enum EstadoArchivo {
  PENDIENTE,
  DISPONIBLE,
  CUARENTENA,
  RECHAZADO,
  ELIMINADO;

  /** True only when the antivirus released the file and it has not been removed. */
  public boolean liberado() {
    return this == DISPONIBLE;
  }

  /** True for states that must quarantine any content that references the file. */
  public boolean bloqueaPublicacion() {
    return this == CUARENTENA || this == RECHAZADO || this == ELIMINADO;
  }
}

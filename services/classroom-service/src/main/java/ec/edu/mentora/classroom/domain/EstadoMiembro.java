package ec.edu.mentora.classroom.domain;

/** Lifecycle of a classroom member. */
public enum EstadoMiembro {
  ACTIVO,
  RETIRADO;

  /** Parses the value stored in the database, rejecting anything the schema does not allow. */
  public static EstadoMiembro fromDatabase(String value) {
    if (value == null) {
      throw new NullPointerException("value");
    }
    return switch (value) {
      case "ACTIVO" -> ACTIVO;
      case "RETIRADO" -> RETIRADO;
      default -> throw new IllegalArgumentException("Unknown classroom member state: " + value);
    };
  }
}

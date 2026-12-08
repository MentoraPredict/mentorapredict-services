package ec.edu.mentora.classroom.domain;

/** Kind of entry of the classroom calendar. */
public enum TipoActividadCalendario {
  CLASE,
  EVALUACION,
  ENTREGA,
  EVENTO;

  /** Parses the value stored in the database, rejecting anything the schema does not allow. */
  public static TipoActividadCalendario fromDatabase(String value) {
    if (value == null) {
      throw new NullPointerException("value");
    }
    return switch (value) {
      case "CLASE" -> CLASE;
      case "EVALUACION" -> EVALUACION;
      case "ENTREGA" -> ENTREGA;
      case "EVENTO" -> EVENTO;
      default -> throw new IllegalArgumentException("Unknown calendar entry type: " + value);
    };
  }
}

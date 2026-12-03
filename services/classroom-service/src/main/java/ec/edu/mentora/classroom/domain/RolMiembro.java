package ec.edu.mentora.classroom.domain;

/** Role of a member inside a classroom. */
public enum RolMiembro {
  DOCENTE,
  ESTUDIANTE;

  /** Parses the value stored in the database, rejecting anything the schema does not allow. */
  public static RolMiembro fromDatabase(String value) {
    if (value == null) {
      throw new NullPointerException("value");
    }
    return switch (value) {
      case "DOCENTE" -> DOCENTE;
      case "ESTUDIANTE" -> ESTUDIANTE;
      default -> throw new IllegalArgumentException("Unknown classroom member role: " + value);
    };
  }
}

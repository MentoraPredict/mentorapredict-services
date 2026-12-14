package ec.edu.mentora.classroom.domain;

import java.util.Objects;

/** Lifecycle of a classroom. */
public enum EstadoAula {
  ACTIVA,
  ARCHIVADA;

  /** Parses the value stored in the database, rejecting anything the schema does not allow. */
  public static EstadoAula fromDatabase(String value) {
    Objects.requireNonNull(value, "value");
    return switch (value) {
      case "ACTIVA" -> ACTIVA;
      case "ARCHIVADA" -> ARCHIVADA;
      default -> throw new IllegalArgumentException("Unknown classroom state: " + value);
    };
  }
}

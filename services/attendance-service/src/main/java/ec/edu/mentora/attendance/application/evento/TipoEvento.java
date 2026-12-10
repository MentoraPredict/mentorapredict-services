package ec.edu.mentora.attendance.application.evento;

import java.util.Arrays;

/** Every Module A/B event the attendance projections consume. */
public enum TipoEvento {
  AULA_CREADA("AulaCreada"),
  ESTUDIANTE_MATRICULADO("EstudianteMatriculado"),
  ESTUDIANTE_RETIRADO("EstudianteRetirado"),
  AULA_CERRADA("AulaCerrada"),
  VINCULO_REPRESENTANTE_CREADO("VinculoRepresentanteCreado"),
  VINCULO_REPRESENTANTE_REVOCADO("VinculoRepresentanteRevocado");

  private final String nombre;

  TipoEvento(String nombre) {
    this.nombre = nombre;
  }

  public String nombre() {
    return nombre;
  }

  public static TipoEvento desde(String tipo) {
    return Arrays.stream(values())
        .filter(evento -> evento.nombre.equals(tipo))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("Unknown attendance event " + tipo));
  }
}

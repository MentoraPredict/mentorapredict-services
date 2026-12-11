package ec.edu.mentora.attendance.application.evento;

/** Consumed topic of Module A/B. The property key selects the configured topic name. */
public enum TopicoAtt {
  AULA("aula"),
  PERSONA("persona");

  private final String clave;

  TopicoAtt(String clave) {
    this.clave = clave;
  }

  public String clave() {
    return clave;
  }
}

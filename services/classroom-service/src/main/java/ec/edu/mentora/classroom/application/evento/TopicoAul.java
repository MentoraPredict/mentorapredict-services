package ec.edu.mentora.classroom.application.evento;

/** Consumed topic of Module A/B. The property key selects the configured topic name. */
public enum TopicoAul {
  PERSONA("persona"),
  MATRICULA("matricula"),
  PARALELO("paralelo"),
  DISTRIBUTIVO("distributivo"),
  PERIODO("periodo"),
  HORARIO("horario");

  private final String clave;

  TopicoAul(String clave) {
    this.clave = clave;
  }

  public String clave() {
    return clave;
  }

  /** Resolves the topic from its configuration key, ignoring case. */
  public static TopicoAul desde(String valor) {
    for (TopicoAul topico : values()) {
      if (topico.clave.equalsIgnoreCase(valor)) {
        return topico;
      }
    }
    throw new IllegalArgumentException("Unknown classroom topic " + valor);
  }
}

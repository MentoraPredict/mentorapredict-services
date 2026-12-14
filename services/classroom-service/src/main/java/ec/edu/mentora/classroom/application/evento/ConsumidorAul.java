package ec.edu.mentora.classroom.application.evento;

/** Stable name of each consumer inside the inbox, one per consumed topic. */
public enum ConsumidorAul {
  PERSONA("aul.persona"),
  MATRICULA("aul.matricula"),
  PARALELO("aul.paralelo"),
  DISTRIBUTIVO("aul.distributivo"),
  PERIODO("aul.periodo"),
  HORARIO("aul.horario");

  private final String clave;

  ConsumidorAul(String clave) {
    this.clave = clave;
  }

  public String clave() {
    return clave;
  }
}

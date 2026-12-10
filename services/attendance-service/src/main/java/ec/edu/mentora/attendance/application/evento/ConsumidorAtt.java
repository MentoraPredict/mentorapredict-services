package ec.edu.mentora.attendance.application.evento;

/** Stable name of each consumer inside the inbox, one per consumed topic. */
public enum ConsumidorAtt {
  AULA("att.aula"),
  PERSONA("att.persona");

  private final String clave;

  ConsumidorAtt(String clave) {
    this.clave = clave;
  }

  public String clave() {
    return clave;
  }
}

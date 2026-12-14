package ec.edu.mentora.classroom.domain;

/**
 * Counters of classroom activity for one hour.
 *
 * <p>The counters are aggregates of the whole classroom: they carry no student identifier, so the
 * event of the aggregate can never be used to single out a minor.
 */
public record ContadoresActividad(
    int accesos,
    int entregasATiempo,
    int entregasTardias,
    int participaciones,
    int minutosActividad) {

  public static final ContadoresActividad CERO = new ContadoresActividad(0, 0, 0, 0, 0);

  public ContadoresActividad {
    if (accesos < 0
        || entregasATiempo < 0
        || entregasTardias < 0
        || participaciones < 0
        || minutosActividad < 0) {
      throw new IllegalArgumentException("Activity counters cannot be negative");
    }
  }

  /** Whether every counter is zero, which makes the registration meaningless. */
  public boolean esVacio() {
    return accesos == 0
        && entregasATiempo == 0
        && entregasTardias == 0
        && participaciones == 0
        && minutosActividad == 0;
  }
}

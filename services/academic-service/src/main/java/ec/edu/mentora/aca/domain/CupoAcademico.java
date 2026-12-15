package ec.edu.mentora.aca.domain;

/** Capacity and occupied places for a parallel/group. */
public record CupoAcademico(int capacidad, int ocupados) {
  public CupoAcademico {
    if (capacidad < 1 || ocupados < 0 || ocupados > capacidad) {
      throw new ExcepcionDominioAcademico("Academic capacity or occupancy is invalid");
    }
  }

  public int disponibles() {
    return capacidad - ocupados;
  }

  public CupoAcademico ocupar() {
    if (ocupados == capacidad) {
      throw new ExcepcionDominioAcademico("Academic capacity is full");
    }
    return new CupoAcademico(capacidad, ocupados + 1);
  }

  public CupoAcademico liberar() {
    if (ocupados == 0) {
      throw new ExcepcionDominioAcademico("There are no occupied places to release");
    }
    return new CupoAcademico(capacidad, ocupados - 1);
  }

  public CupoAcademico cambiarCapacidad(int nuevaCapacidad) {
    return new CupoAcademico(nuevaCapacidad, ocupados);
  }
}

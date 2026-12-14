package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.PaginaAcademica;
import ec.edu.mentora.aca.application.port.in.SolicitudPagina;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

final class PaginasAcademicas {
  private PaginasAcademicas() {}

  static <T> PaginaAcademica<T> crear(
      List<T> filas, SolicitudPagina solicitud, Function<T, UUID> id) {
    boolean hayMas = filas.size() > solicitud.tamano();
    List<T> visibles = hayMas ? filas.subList(0, solicitud.tamano()) : filas;
    Optional<UUID> siguiente =
        hayMas ? Optional.of(id.apply(visibles.get(visibles.size() - 1))) : Optional.empty();
    return new PaginaAcademica<>(visibles, siguiente);
  }
}

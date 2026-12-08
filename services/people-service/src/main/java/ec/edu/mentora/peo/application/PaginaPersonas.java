package ec.edu.mentora.peo.application;

import java.util.List;

public record PaginaPersonas(
    List<PersonaResumen> elementos, int pagina, int tamano, long totalElementos, int totalPaginas) {
  public PaginaPersonas {
    elementos = List.copyOf(elementos);
  }
}

package ec.edu.mentora.peo.infrastructure;

import ec.edu.mentora.peo.application.FiltroPersonas;
import ec.edu.mentora.peo.application.PaginaPersonas;
import java.util.ArrayList;
import java.util.Objects;

/** Executes the count and page queries within the caller's transaction. */
final class PersonasPaginadasJdbc {
  private final TenantJdbc jdbc;
  private final String select;
  private final PersonasSqlFilter filtros = new PersonasSqlFilter();
  private final PersonaResumenRowMapper mapper = new PersonaResumenRowMapper();

  PersonasPaginadasJdbc(TenantJdbc jdbc, String select) {
    this.jdbc = jdbc;
    this.select = select;
  }

  PaginaPersonas listar(FiltroPersonas filtro) {
    PersonasSqlFilter.PreparedFilter predicado = filtros.preparar(filtro);
    long total =
        Objects.requireNonNull(
            jdbc.queryForObject(
                "select count(*) from persona p where " + predicado.where(),
                Long.class,
                predicado.arguments().toArray()));
    ArrayList<Object> args = new ArrayList<>(predicado.arguments());
    args.add(filtro.tamano());
    args.add(filtro.offset());
    return new PaginaPersonas(
        jdbc.query(
            select + predicado.where() + " order by p.id limit ? offset ?", mapper, args.toArray()),
        filtro.pagina(),
        filtro.tamano(),
        total,
        (int) ((total + filtro.tamano() - 1) / filtro.tamano()));
  }
}

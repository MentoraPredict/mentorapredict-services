package ec.edu.mentora.peo.infrastructure;

import ec.edu.mentora.peo.application.FiltroPersonas;
import java.util.ArrayList;
import java.util.List;

final class PersonasSqlFilter {
  PreparedFilter preparar(FiltroPersonas filtro) {
    StringBuilder where = new StringBuilder("p.tenant_id = ?");
    List<Object> args = new ArrayList<>();
    if (filtro.id() != null) {
      where.append(" and p.id = ?");
      args.add(filtro.id());
    }
    if (filtro.estado() != null) {
      where.append(" and p.estado = ?");
      args.add(filtro.estado().name());
    }
    if (filtro.rol() != null) {
      String tabla = tablaRol(filtro.rol().name());
      where.append(
          " and exists (select 1 from "
              + tabla
              + " r where r.tenant_id = p.tenant_id and r.persona_id = p.id and r.estado = 'ACTIVO')");
    }
    return new PreparedFilter(where.toString(), List.copyOf(args));
  }

  private String tablaRol(String rol) {
    return switch (rol) {
      case "ESTUDIANTE" -> "perfil_estudiante";
      case "DOCENTE" -> "perfil_docente";
      case "REPRESENTANTE" -> "perfil_representante";
      default -> throw new IllegalArgumentException("Unsupported institutional role");
    };
  }

  record PreparedFilter(String where, List<Object> arguments) {}
}

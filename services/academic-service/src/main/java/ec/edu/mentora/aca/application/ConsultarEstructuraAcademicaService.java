package ec.edu.mentora.aca.application;

import ec.edu.mentora.aca.application.port.in.ConsultarCursosUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarEstructuraAcademicaUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarGruposUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarNivelesUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarPeriodosUseCase;
import ec.edu.mentora.aca.application.port.in.PaginaAcademica;
import ec.edu.mentora.aca.application.port.in.SolicitudPagina;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Reads a bounded, single-snapshot structure. */
public class ConsultarEstructuraAcademicaService implements ConsultarEstructuraAcademicaUseCase {
  public record Fuentes(
      ConsultarPeriodosUseCase periodos,
      ConsultarNivelesUseCase niveles,
      ConsultarCursosUseCase cursos,
      ConsultarGruposUseCase grupos) {}

  private final Fuentes fuentes;
  private final int limite;

  protected ConsultarEstructuraAcademicaService(Fuentes fuentes, int limite) {
    this.fuentes = fuentes;
    this.limite = limite;
  }

  public static ConsultarEstructuraAcademicaService crear(Fuentes fuentes, int limite) {
    if (limite < 1 || limite == Integer.MAX_VALUE) {
      throw new IllegalArgumentException("Structure limit must be positive");
    }
    return new ConsultarEstructuraAcademicaService(
        java.util.Objects.requireNonNull(fuentes), limite);
  }

  @Override
  @Transactional(
      readOnly = true,
      isolation = Isolation.REPEATABLE_READ,
      propagation = Propagation.REQUIRES_NEW)
  public EstructuraAcademica consultar() {
    TenantContext.require();
    var periodos = obtener(fuentes.periodos()::pagina, limite);
    var niveles = obtener(fuentes.niveles()::pagina, limite - periodos.size());
    var cursos = obtener(fuentes.cursos()::pagina, limite - periodos.size() - niveles.size());
    var grupos =
        obtener(
            fuentes.grupos()::pagina, limite - periodos.size() - niveles.size() - cursos.size());
    return new EstructuraAcademica(periodos, niveles, cursos, grupos);
  }

  private static <T> List<T> obtener(
      Function<SolicitudPagina, PaginaAcademica<T>> consulta, int restante) {
    List<T> elementos = new ArrayList<>();
    Optional<UUID> cursor = Optional.empty();
    do {
      int disponible = restante - elementos.size();
      int tamano = Math.min(SolicitudPagina.MAXIMO, disponible + 1);
      PaginaAcademica<T> pagina = consulta.apply(new SolicitudPagina(tamano, cursor));
      elementos.addAll(pagina.elementos());
      if (elementos.size() > restante) {
        throw new EstructuraAcademicaExcedeLimiteException();
      }
      cursor = pagina.siguiente();
    } while (cursor.isPresent());
    return List.copyOf(elementos);
  }
}

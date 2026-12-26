package ec.edu.mentora.content.application;

import ec.edu.mentora.content.application.port.out.ContenidoRepository;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.EstadoContenido;
import ec.edu.mentora.content.domain.TipoContenido;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** In-memory content repository with the same optimistic-lock contract as the jOOQ adapter. */
@SuppressWarnings("checkstyle:VisibilityModifier") // Fakes expose their state to the tests.
final class ContenidoEnMemoria implements ContenidoRepository {

  final Map<UUID, Contenido> guardados = new LinkedHashMap<>();

  @Override
  public void crear(Contenido contenido) {
    guardados.put(contenido.id(), contenido);
  }

  @Override
  public boolean actualizar(Contenido contenido, long versionEsperada) {
    Contenido actual = guardados.get(contenido.id());
    if (actual == null || actual.version() != versionEsperada) {
      return false;
    }
    guardados.put(contenido.id(), contenido);
    return true;
  }

  @Override
  public Optional<Contenido> buscar(UUID contenidoId) {
    return Optional.ofNullable(guardados.get(contenidoId));
  }

  @Override
  public Optional<Contenido> buscarParaActualizar(UUID contenidoId) {
    return buscar(contenidoId);
  }

  @Override
  public List<Contenido> buscarPorArchivo(UUID archivoId) {
    return guardados.values().stream()
        .filter(contenido -> archivoId.equals(contenido.archivoId()))
        .toList();
  }

  @Override
  public List<Contenido> listar(
      @Nullable UUID aulaId,
      @Nullable UUID unidadId,
      @Nullable EstadoContenido estado,
      @Nullable TipoContenido tipo) {
    return guardados.values().stream()
        .filter(contenido -> aulaId == null || aulaId.equals(contenido.aulaId()))
        .filter(contenido -> unidadId == null || unidadId.equals(contenido.unidadId()))
        .filter(contenido -> estado == null || estado == contenido.estado())
        .filter(contenido -> tipo == null || tipo == contenido.tipo())
        .toList();
  }
}

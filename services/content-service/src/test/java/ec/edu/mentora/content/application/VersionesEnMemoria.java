package ec.edu.mentora.content.application;

import ec.edu.mentora.content.application.port.out.VersionContenidoRepository;
import ec.edu.mentora.content.domain.VersionContenido;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** In-memory append-only version repository; overwriting a version fails the test. */
@SuppressWarnings("checkstyle:VisibilityModifier") // Fakes expose their state to the tests.
final class VersionesEnMemoria implements VersionContenidoRepository {

  final Map<UUID, VersionContenido> porId = new LinkedHashMap<>();
  int guardadas;

  @Override
  public int siguienteNumero(UUID contenidoId) {
    return porId.values().stream()
            .filter(version -> version.contenidoId().equals(contenidoId))
            .mapToInt(VersionContenido::numero)
            .max()
            .orElse(0)
        + 1;
  }

  @Override
  public void guardar(VersionContenido version) {
    boolean repetida =
        porId.values().stream()
            .anyMatch(
                existente ->
                    existente.contenidoId().equals(version.contenidoId())
                        && existente.numero() == version.numero());
    if (repetida) {
      throw new IllegalStateException("A published version is immutable");
    }
    porId.put(version.id(), version);
    guardadas++;
  }

  @Override
  public Optional<VersionContenido> buscarPorId(UUID versionId) {
    return Optional.ofNullable(porId.get(versionId));
  }

  @Override
  public Optional<VersionContenido> buscar(UUID contenidoId, int numero) {
    return porId.values().stream()
        .filter(version -> version.contenidoId().equals(contenidoId) && version.numero() == numero)
        .findFirst();
  }

  @Override
  public List<VersionContenido> listar(UUID contenidoId) {
    return porId.values().stream()
        .filter(version -> version.contenidoId().equals(contenidoId))
        .sorted((a, b) -> Integer.compare(a.numero(), b.numero()))
        .toList();
  }
}

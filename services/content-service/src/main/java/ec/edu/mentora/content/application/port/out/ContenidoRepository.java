package ec.edu.mentora.content.application.port.out;

import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.EstadoContenido;
import ec.edu.mentora.content.domain.TipoContenido;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Output port of the content aggregate. */
public interface ContenidoRepository {

  void crear(Contenido contenido);

  /** Updates the working copy and returns false when the optimistic version no longer matches. */
  boolean actualizar(Contenido contenido, long versionEsperada);

  Optional<Contenido> buscar(UUID contenidoId);

  /** Loads the content with a row lock for a write use case. */
  Optional<Contenido> buscarParaActualizar(UUID contenidoId);

  List<Contenido> buscarPorArchivo(UUID archivoId);

  List<Contenido> listar(
      @Nullable UUID aulaId,
      @Nullable UUID unidadId,
      @Nullable EstadoContenido estado,
      @Nullable TipoContenido tipo);
}

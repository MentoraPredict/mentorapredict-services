package ec.edu.mentora.content.application.port.out;

import ec.edu.mentora.content.domain.ReferenciaArchivo;
import java.util.Optional;
import java.util.UUID;

/** Output port of the file projection consumed from {@code mp.fil.archivo.v1}. */
public interface ReferenciaArchivoRepository {

  Optional<ReferenciaArchivo> buscar(UUID archivoId);

  void guardar(ReferenciaArchivo referencia);
}

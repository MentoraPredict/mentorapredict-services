package ec.edu.mentora.content.application.port.out;

import ec.edu.mentora.content.domain.SagaArchivo;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Output port of the upload and antivirus review sagas of file contents. */
public interface SagaArchivoRepository {

  Optional<SagaArchivo> buscar(UUID sagaId);

  /** Returns the most recent saga of the file, whether open or already resolved. */
  Optional<SagaArchivo> buscarPorArchivo(UUID archivoId);

  /** Returns the sagas that still wait for an upload or an antivirus verdict. */
  List<SagaArchivo> listarAbiertas();

  /** Institutions with at least one saga, used by the reconciliation job to enter each tenant. */
  List<UUID> tenants();

  void guardar(SagaArchivo saga);
}

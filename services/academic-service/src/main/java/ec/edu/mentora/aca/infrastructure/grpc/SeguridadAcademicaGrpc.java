package ec.edu.mentora.aca.infrastructure.grpc;

import io.grpc.Metadata;
import java.util.UUID;

/**
 * Platform implementation must authenticate and authorize each method, returning its trusted
 * tenant.
 */
public interface SeguridadAcademicaGrpc {
  UUID autenticarYAutorizar(String metodo, Metadata metadatos);
}

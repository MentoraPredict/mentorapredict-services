package ec.edu.mentora.aca.infrastructure.grpc;

import java.util.Set;
import java.util.UUID;

/** Platform-reviewed policy must deny unlisted methods and authorize the subject for the tenant. */
public interface PoliticaAutorizacionAcademica {
  boolean permite(String metodo, String sujeto, UUID tenant, Set<String> roles);
}

package ec.edu.mentora.classroom.application.port.out;

import ec.edu.mentora.classroom.domain.Anuncio;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Output port for the announcements of a classroom. */
public interface AnuncioRepository {

  /** Inserts the announcement of the current tenant. */
  void save(Anuncio anuncio);

  /** Finds an announcement of the classroom, or empty when it belongs to another one. */
  Optional<Anuncio> find(UUID aulaId, UUID anuncioId);

  /** Pinned announcements first, then the newest ones. */
  List<Anuncio> listar(UUID aulaId);
}

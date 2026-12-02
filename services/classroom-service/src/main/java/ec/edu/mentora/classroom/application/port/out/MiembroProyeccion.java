package ec.edu.mentora.classroom.application.port.out;

import ec.edu.mentora.classroom.application.proyeccion.RolMiembro;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Output port of the classroom membership projection. */
public interface MiembroProyeccion {

  /** Adds the member or reactivates it when it had been withdrawn. */
  void activar(UUID aulaId, UUID usuarioId, RolMiembro rol, @Nullable String nombreVisible);

  /** Marks the member as withdrawn. It is a no-op when the member is not active. */
  void retirar(UUID aulaId, UUID usuarioId);
}

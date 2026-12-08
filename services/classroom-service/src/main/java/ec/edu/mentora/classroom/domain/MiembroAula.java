package ec.edu.mentora.classroom.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * One person inside a classroom.
 *
 * <p>The pair (classroom, user) identifies the member, which is why the record has no identifier of
 * its own. A withdrawn member keeps its row so the history of the classroom is preserved; the
 * database constraint and the compact constructor agree that a withdrawn member always has its
 * removal time and an active one never does.
 */
public record MiembroAula(
    UUID aulaId,
    UUID usuarioId,
    RolMiembro rol,
    EstadoMiembro estado,
    @Nullable String nombreVisible,
    Instant unidoEn,
    @Nullable Instant retiradoEn) {

  public MiembroAula {
    Objects.requireNonNull(aulaId, "aulaId");
    Objects.requireNonNull(usuarioId, "usuarioId");
    Objects.requireNonNull(rol, "rol");
    Objects.requireNonNull(estado, "estado");
    Objects.requireNonNull(unidoEn, "unidoEn");
    if (nombreVisible != null && nombreVisible.isBlank()) {
      throw new IllegalArgumentException("The visible name cannot be blank");
    }
    if (estado == EstadoMiembro.ACTIVO && retiradoEn != null) {
      throw new IllegalArgumentException("An active member cannot have a removal time");
    }
    if (estado == EstadoMiembro.RETIRADO && retiradoEn == null) {
      throw new IllegalArgumentException("A withdrawn member requires a removal time");
    }
  }

  /** Whether the member is currently part of the classroom. */
  public boolean estaActivo() {
    return estado == EstadoMiembro.ACTIVO;
  }
}

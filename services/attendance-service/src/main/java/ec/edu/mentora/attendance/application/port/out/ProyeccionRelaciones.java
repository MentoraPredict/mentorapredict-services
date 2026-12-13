package ec.edu.mentora.attendance.application.port.out;

import java.time.Instant;
import java.util.UUID;

/**
 * Local projection of the Module A/B relationships the attendance authorization needs.
 *
 * <p>Every write is idempotent and timestamp-guarded: a duplicate or an out-of-order event never
 * leaves an active link where the newer business event already deactivated it.
 */
public interface ProyeccionRelaciones {

  void docenteDeAula(UUID aulaId, UUID docenteId, Instant creadaEn);

  void matricular(UUID aulaId, UUID estudianteId, Instant matriculadoEn);

  void retirar(UUID aulaId, UUID estudianteId, Instant retiradoEn);

  /** Links the representative; a newer event wins and a tombstone keeps it revoked. */
  void vincular(UUID vinculoId, UUID representanteId, UUID estudianteId, Instant ocurridoEn);

  void revocarVinculo(UUID vinculoId, UUID representanteId, UUID estudianteId, Instant ocurridoEn);
}

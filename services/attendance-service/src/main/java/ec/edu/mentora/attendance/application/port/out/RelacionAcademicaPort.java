package ec.edu.mentora.attendance.application.port.out;

import java.util.Set;
import java.util.UUID;

/**
 * Academic relationships required by the attendance authorization rules.
 *
 * <p>The data comes from an authorized projection of module B, never from a claim of the access
 * token. An empty projection denies the operation.
 */
public interface RelacionAcademicaPort {
  boolean docenteAsignado(UUID aulaId, UUID docenteId);

  boolean estudianteMatriculado(UUID aulaId, UUID estudianteId);

  boolean representanteVinculado(UUID representanteId, UUID estudianteId);

  boolean representanteTieneEstudianteEnAula(UUID representanteId, UUID aulaId);

  Set<UUID> estudiantesRepresentados(UUID representanteId);
}

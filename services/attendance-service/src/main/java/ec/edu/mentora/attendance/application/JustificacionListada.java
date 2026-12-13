package ec.edu.mentora.attendance.application;

import ec.edu.mentora.attendance.domain.Justification;
import java.util.UUID;

/** One justification of a paginated list, with the student and classroom it belongs to. */
public record JustificacionListada(Justification justificacion, UUID estudianteId, UUID aulaId) {}

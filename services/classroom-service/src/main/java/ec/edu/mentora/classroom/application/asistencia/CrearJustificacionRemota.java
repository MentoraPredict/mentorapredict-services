package ec.edu.mentora.classroom.application.asistencia;

import java.util.UUID;

/** Requests a justification backed by a Module A file-service identifier. */
public record CrearJustificacionRemota(
    UUID asistenciaId,
    String motivo,
    String archivoEvidenciaId,
    String idempotencyKey,
    String autorizacion) {}

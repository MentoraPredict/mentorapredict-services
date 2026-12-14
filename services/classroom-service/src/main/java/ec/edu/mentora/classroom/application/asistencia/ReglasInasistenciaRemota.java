package ec.edu.mentora.classroom.application.asistencia;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Absence rules of the institution. */
public record ReglasInasistenciaRemota(
    int diasCorreccion,
    int diasFaltaConsecutiva,
    int umbralPreaviso,
    int umbralCritico,
    long version,
    Instant actualizadaEn,
    @Nullable UUID actualizadaPor) {}

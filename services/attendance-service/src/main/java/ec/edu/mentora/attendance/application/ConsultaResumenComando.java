package ec.edu.mentora.attendance.application;

import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Scope of one attendance summary. */
public record ConsultaResumenComando(
    UUID estudianteId, @Nullable UUID aulaId, LocalDate desde, LocalDate hasta) {}

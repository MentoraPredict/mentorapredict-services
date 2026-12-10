package ec.edu.mentora.classroom.application.asistencia;

import java.time.LocalDate;
import java.util.UUID;

/** Opens the roll call of a classroom and date, forwarding the caller's bearer token. */
public record AbrirPaseDeListaRemoto(UUID aulaId, LocalDate fecha, String autorizacion) {}

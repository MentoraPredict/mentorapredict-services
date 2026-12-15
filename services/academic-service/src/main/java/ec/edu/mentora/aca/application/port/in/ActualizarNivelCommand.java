package ec.edu.mentora.aca.application.port.in;

import ec.edu.mentora.aca.domain.EstadoNivelEducativo;
import java.util.UUID;

public record ActualizarNivelCommand(
    UUID id, String codigo, String nombre, int orden, EstadoNivelEducativo estado) {}

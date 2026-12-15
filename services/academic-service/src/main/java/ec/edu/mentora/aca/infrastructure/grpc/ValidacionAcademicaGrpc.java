package ec.edu.mentora.aca.infrastructure.grpc;

import ec.edu.mentora.aca.application.port.in.SolicitudPagina;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/** Validates untrusted transport values before invoking application ports. */
final class ValidacionAcademicaGrpc {
  private ValidacionAcademicaGrpc() {}

  static UUID id(String valor) {
    UUID id = UUID.fromString(valor);
    if (!id.toString().equalsIgnoreCase(valor)) {
      throw new IllegalArgumentException("Invalid UUID");
    }
    return id;
  }

  static LocalDate fecha(String valor) {
    try {
      return LocalDate.parse(valor);
    } catch (java.time.format.DateTimeParseException error) {
      throw new IllegalArgumentException("Invalid date", error);
    }
  }

  static long version(boolean presente, long valor) {
    if (!presente || valor < 0) {
      throw new IllegalArgumentException("Invalid expected version");
    }
    return valor;
  }

  static SolicitudPagina primeraPagina(int tamano, String token) {
    if (!token.isEmpty()) {
      throw new IllegalArgumentException("Cursor protection is unavailable");
    }
    return new SolicitudPagina(tamano, Optional.empty());
  }
}

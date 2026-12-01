package ec.edu.mentora.peo.domain;

import java.util.Objects;
import java.util.UUID;

/** Person identity and protected personal attributes; institutional roles live in profiles. */
public record Persona(UUID id, DatosPersonalesCifrados datos, EstadoPersona estado) {
  public Persona {
    Objects.requireNonNull(id, "id is required");
    Objects.requireNonNull(datos, "encrypted personal data is required");
    Objects.requireNonNull(estado, "state is required");
  }

  public Persona actualizarDatos(DatosPersonalesCifrados nuevosDatos) {
    return new Persona(id, nuevosDatos, estado);
  }

  public static Persona registrar(UUID id, byte[] datosCifrados) {
    return new Persona(id, new DatosPersonalesCifrados(datosCifrados), EstadoPersona.ACTIVA);
  }
}

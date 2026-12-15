package ec.edu.mentora.peo.application.evento;

import java.util.Map;
import java.util.Set;

/** Validates the local v1 JSON event before it is persisted in the outbox. */
public final class ValidacionEventoPeo {
  private static final Set<String> PERSONA = Set.of("personaId", "estado");
  private static final Set<String> VINCULO =
      Set.of("estudianteId", "representanteId", "tipo", "principal");

  private ValidacionEventoPeo() {}

  public static void validar(EventoPeo evento) {
    validarEnvelope(evento);
    Map<String, Object> data = evento.data();
    switch (evento.tipo()) {
      case "EVT-PEO-PersonaRegistrada",
          "EVT-PEO-DatosPersonalesActualizados",
          "EVT-PEO-PerfilEstudianteRegistrado",
          "EVT-PEO-PerfilDocenteRegistrado",
          "EVT-PEO-PerfilRepresentanteRegistrado" ->
          validarPersona(data);
      case "EVT-PEO-VinculoFamiliarRegistrado" -> validarVinculo(data);
      default -> throw new IllegalArgumentException("Unknown PEO event type");
    }
  }

  private static void validarEnvelope(EventoPeo evento) {
    if (evento.id() == null
        || evento.tenantId() == null
        || evento.correlationId() == null
        || evento.tipo() == null
        || evento.agregadoId() == null
        || evento.occurredAt() == null
        || evento.schemaVersion() != 1) {
      throw new IllegalArgumentException("Invalid PEO event envelope");
    }
  }

  private static void validarPersona(Map<String, Object> data) {
    if (!data.keySet().equals(PERSONA)
        || !(data.get("personaId") instanceof String)
        || !(data.get("estado") instanceof String)) {
      throw new IllegalArgumentException("Invalid PEO person event data");
    }
  }

  private static void validarVinculo(Map<String, Object> data) {
    if (!data.keySet().equals(VINCULO)
        || !(data.get("estudianteId") instanceof String)
        || !(data.get("representanteId") instanceof String)
        || !(data.get("tipo") instanceof String)
        || !(data.get("principal") instanceof Boolean)) {
      throw new IllegalArgumentException("Invalid PEO relationship event data");
    }
  }
}

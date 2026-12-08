package ec.edu.mentora.peo.application.evento;

import ec.edu.mentora.peo.domain.VinculoEstudianteRepresentante;
import ec.edu.mentora.platform.correlation.CorrelationContext;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public final class EventosPeo {
  public static final String TOPIC = "mp.b.persona.v1";
  private final IdGenerator ids;
  private final Clock clock;

  public EventosPeo(IdGenerator ids, Clock clock) {
    this.ids = ids;
    this.clock = clock;
  }

  public EventoPeo personaRegistrada(UUID personaId, String estado) {
    return evento(
        "EVT-PEO-PersonaRegistrada",
        personaId,
        Map.of("personaId", personaId.toString(), "estado", estado));
  }

  public EventoPeo datosPersonalesActualizados(UUID personaId, String estado) {
    return evento(
        "EVT-PEO-DatosPersonalesActualizados",
        personaId,
        Map.of("personaId", personaId.toString(), "estado", estado));
  }

  public EventoPeo perfilEstudianteRegistrado(UUID personaId, String estado) {
    return evento(
        "EVT-PEO-PerfilEstudianteRegistrado",
        personaId,
        Map.of("personaId", personaId.toString(), "estado", estado));
  }

  public EventoPeo perfilDocenteRegistrado(UUID personaId, String estado) {
    return evento(
        "EVT-PEO-PerfilDocenteRegistrado",
        personaId,
        Map.of("personaId", personaId.toString(), "estado", estado));
  }

  public EventoPeo perfilRepresentanteRegistrado(UUID personaId, String estado) {
    return evento(
        "EVT-PEO-PerfilRepresentanteRegistrado",
        personaId,
        Map.of("personaId", personaId.toString(), "estado", estado));
  }

  public EventoPeo vinculoFamiliarRegistrado(VinculoEstudianteRepresentante vinculo) {
    return evento(
        "EVT-PEO-VinculoFamiliarRegistrado",
        vinculo.estudianteId(),
        Map.of(
            "estudianteId", vinculo.estudianteId().toString(),
            "representanteId", vinculo.representanteId().toString(),
            "tipo", vinculo.tipo().name(),
            "principal", vinculo.principal()));
  }

  private EventoPeo evento(String tipo, UUID agregadoId, Map<String, Object> data) {
    UUID id = ids.newId();
    String correlacion = CorrelationContext.current().orElse(id.toString());
    return new EventoPeo(
        id,
        TenantContext.require(),
        correlacion,
        tipo,
        agregadoId.toString(),
        1,
        Instant.now(clock),
        data);
  }
}
